package com.example.ui.hierarchy

import com.example.ui.components.CollapsibleScrollHeaderLayout

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.HierarchyNodeEntity
import com.example.data.repository.HierarchyRepository
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HrmsExecBg
import com.example.ui.theme.HrmsExecBorder
import com.example.ui.theme.HrmsExecGold
import com.example.ui.theme.HrmsExecGoldSoft
import com.example.ui.theme.HrmsExecPrimary
import com.example.ui.theme.HrmsExecSlate
import com.example.ui.theme.HrmsExecSlateDark
import com.example.ui.theme.HrmsExecSurface
import com.example.util.HierarchyExportEngine
import com.example.viewmodel.HierarchyFilterChip
import com.example.viewmodel.HierarchyViewModel
import com.example.viewmodel.ResolvedHierarchyNode

@Composable
fun DepartmentHierarchyScreen(
    viewModel: HierarchyViewModel,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val isAdmin = viewModel.isAdminOrForester

    var viewMode by remember { mutableIntStateOf(0) } // 0 = Tree View, 1 = Directory List
    var selectedProfile by remember { mutableStateOf<ResolvedHierarchyNode?>(null) }
    var editingNode by remember { mutableStateOf<HierarchyNodeEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val allNodes by viewModel.resolvedNodes.collectAsStateWithLifecycle()
    val filteredNodes by viewModel.filteredNodes.collectAsStateWithLifecycle()
    val kpi by viewModel.kpi.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val expandedLevels by viewModel.expandedLevels.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()

    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            onShowMessage(it)
            viewModel.clearMessage()
        }
    }

    val groupedByLevel = remember(filteredNodes) {
        filteredNodes.groupBy { it.node.level }.toSortedMap()
    }

    Scaffold(
        containerColor = HrmsExecBg,
        floatingActionButton = {
            if (isAdmin) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = HrmsExecPrimary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("hierarchy_add_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "નવો હોદ્દો / અધિકારી ઉમેરો")
                }
            }
        }
    ) { innerPadding ->
        CollapsibleScrollHeaderLayout(
            resetKey = viewMode,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            header = {
            // Official Executive Top Header
            Surface(color = HeaderDeepGreen, shadowElevation = 4.dp) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("hierarchy_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "પાછા જાઓ", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "વિભાગ પદાનુક્રમ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Department Hierarchy • ખોડિયાર રાઉન્ડ",
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 10.5.sp,
                                color = Color(0xFFEBD17E)
                            )
                        }
                        IconButton(
                            onClick = {
                                HierarchyExportEngine.exportAndSharePdf(context, filteredNodes, viewModel.currentOfficerName)
                                    .onFailure { onShowMessage("PDF બનાવી શકાયું નહીં.") }
                            },
                            modifier = Modifier.testTag("hierarchy_export_pdf_button")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = "A4 PDF એક્સપોર્ટ", tint = HrmsExecGold)
                        }
                        IconButton(
                            onClick = {
                                HierarchyExportEngine.shareWhatsAppDirectory(context, filteredNodes)
                            },
                            modifier = Modifier.testTag("hierarchy_share_wa_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "WhatsApp પર શેર કરો", tint = Color.White)
                        }
                    }

                    // View Mode Switcher (Tree View | Contact Directory)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ModeToggleButton(
                            modifier = Modifier.weight(1f).testTag("hierarchy_mode_tree"),
                            selected = viewMode == 0,
                            label = "ટ્રી-ચાર્ટ વ્યૂ",
                            icon = Icons.Filled.AccountTree,
                            onClick = { viewMode = 0 }
                        )
                        ModeToggleButton(
                            modifier = Modifier.weight(1f).testTag("hierarchy_mode_directory"),
                            selected = viewMode == 1,
                            label = "સંપર્ક ડિરેક્ટરી",
                            icon = Icons.Filled.FormatListBulleted,
                            onClick = { viewMode = 1 }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(HeaderRoyalGold)
                    )
                }
            }
            },
            content = {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Official 4-Tier Administrative Unit Order Banner
                item {
                    Surface(
                        color = HeaderDeepGreen,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HeaderRoyalGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hierarchy_unit_order_banner")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "વહીવટી એકમોનો સત્તાવાર ક્રમ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = HeaderRoyalGold
                            )
                            Text(
                                text = HierarchyRepository.ADMINISTRATIVE_UNIT_ORDER_GU,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }

                // KPI Strip
                item { HierarchyKpiStrip(kpi) }

                // Search Bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = viewModel::updateSearch,
                        placeholder = { Text("નામ, હોદ્દો, બીટ કે મોબાઈલ નંબરથી શોધો...", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = HrmsExecPrimary) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { viewModel.updateSearch("") }) {
                                    Icon(Icons.Filled.Close, contentDescription = "સાફ કરો", tint = HrmsExecSlate)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = HrmsExecSurface,
                            unfocusedContainerColor = HrmsExecSurface,
                            focusedBorderColor = HrmsExecPrimary,
                            unfocusedBorderColor = HrmsExecBorder
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("hierarchy_search_input")
                    )
                }

                // Quick Filter Chips
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HierarchyFilterChip.entries.forEach { chip ->
                            FilterChip(
                                selected = selectedFilter == chip,
                                onClick = { viewModel.selectFilter(chip) },
                                label = { Text(chip.labelGu, fontSize = 11.5.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = HrmsExecPrimary,
                                    selectedLabelColor = Color.White,
                                    containerColor = HrmsExecSurface
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selectedFilter == chip,
                                    borderColor = HrmsExecBorder,
                                    selectedBorderColor = HrmsExecPrimary
                                )
                            )
                        }
                    }
                }

                // Optional Admin primary button row
                if (isAdmin) {
                    item {
                        Button(
                            onClick = { showAddDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = HrmsExecPrimary),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("hierarchy_add_top_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("નવો હોદ્દો / અધિકારી ઉમેરો", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (viewMode == 0) {
                    // 7-Level Interactive Vertical Tree View with Connector Lines
                    val levelKeys = groupedByLevel.keys.toList()
                    levelKeys.forEachIndexed { levelIdx, lvl ->
                        val itemsAtLevel = groupedByLevel[lvl].orEmpty()
                        val isExpanded = lvl in expandedLevels
                        item(key = "lvl_header_$lvl") {
                            Column {
                                // Vertical Tree Connector Line from previous level
                                if (levelIdx > 0) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(2.dp)
                                                .height(16.dp)
                                                .background(if (lvl == 5) HrmsExecGold else HrmsExecPrimary.copy(alpha = 0.4f))
                                        )
                                    }
                                }

                                // Collapsible Level Header Banner
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.toggleLevelExpanded(lvl) }
                                        .testTag("hierarchy_level_toggle_$lvl"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (lvl == 5) HrmsExecPrimary else HrmsExecSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (lvl == 5) HrmsExecGold else HrmsExecBorder
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = HierarchyRepository.levelLabelFor(lvl),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = if (lvl == 5) Color.White else HrmsExecPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${itemsAtLevel.size} હોદ્દા/કર્મચારી",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (lvl == 5) HrmsExecGoldSoft else HrmsExecSlate
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                HierarchyExportEngine.shareWhatsAppDirectory(
                                                    context = context,
                                                    nodes = itemsAtLevel,
                                                    titleOverride = HierarchyRepository.levelLabelFor(lvl)
                                                )
                                            }
                                        ) {
                                            Icon(
                                                Icons.Filled.Share,
                                                contentDescription = "આ લેવલ શેર કરો",
                                                tint = if (lvl == 5) HrmsExecGold else HrmsExecSlate,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                            contentDescription = if (isExpanded) "સંકોચો" else "વિસ્તારો",
                                            tint = if (lvl == 5) Color.White else HrmsExecPrimary
                                        )
                                    }
                                }

                                // Expanded Nodes with crisp left vertical tree stem
                                AnimatedVisibility(visible = isExpanded) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, top = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        itemsAtLevel.forEach { item ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                // Thin horizontal tree branch line
                                                Box(
                                                    modifier = Modifier
                                                        .width(12.dp)
                                                        .height(2.dp)
                                                        .background(
                                                            if (lvl == 5) HrmsExecGold else HrmsExecPrimary.copy(alpha = 0.35f)
                                                        )
                                                )
                                                HierarchyExecutiveCard(
                                                    item = item,
                                                    context = context,
                                                    onClick = { selectedProfile = item },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Clean Contact Directory List View
                    items(filteredNodes, key = { it.node.id }) { item ->
                        HierarchyExecutiveCard(
                            item = item,
                            context = context,
                            onClick = { selectedProfile = item }
                        )
                    }
                }

                if (filteredNodes.isEmpty()) {
                    item {
                        Surface(
                            color = HrmsExecSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, HrmsExecBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "કોઈ મેળ ખાતા અધિકારી કે હોદ્દા મળ્યા નથી.",
                                fontFamily = GujaratiFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = HrmsExecSlate,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                }

                // Official Office Support Staff Note Card
                item {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hierarchy_office_staff_note")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "કચેરી વહીવટી અને હિસાબી સ્ટાફ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = HeaderDeepGreen
                            )
                            Text(
                                text = HierarchyRepository.OFFICE_STAFF_NOTE_GU,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = HrmsExecSlateDark
                            )
                        }
                    }
                }
            }
            }
        )
    }

    selectedProfile?.let { chosen ->
        HierarchyProfileModal(
            item = chosen,
            isAdmin = isAdmin,
            context = context,
            onEdit = {
                editingNode = chosen.node
                selectedProfile = null
            },
            onDelete = {
                viewModel.deleteNode(chosen.node.id)
                selectedProfile = null
            },
            onDismiss = { selectedProfile = null }
        )
    }

    if (showAddDialog) {
        HierarchyEditDialog(
            initial = null,
            allParents = allNodes,
            onSave = viewModel::saveNode,
            onDismiss = { showAddDialog = false }
        )
    }

    editingNode?.let { node ->
        HierarchyEditDialog(
            initial = node,
            allParents = allNodes,
            onSave = viewModel::saveNode,
            onDismiss = { editingNode = null }
        )
    }
}

@Composable
private fun ModeToggleButton(
    modifier: Modifier,
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = if (selected) HrmsExecSurface else Color.White.copy(alpha = 0.12f),
        border = if (selected) BorderStroke(1.dp, HrmsExecGold) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (selected) HrmsExecPrimary else Color.White,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) HrmsExecPrimary else Color.White,
                maxLines = 1
            )
        }
    }
}
