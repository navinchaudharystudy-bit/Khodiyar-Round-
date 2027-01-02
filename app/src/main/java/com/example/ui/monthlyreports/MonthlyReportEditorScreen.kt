package com.example.ui.monthlyreports

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.local.*
import com.example.data.preferences.OfficerSession
import com.example.ui.theme.NotoSansGujaratiFontFamily

private val MrDeepGreen = Color(0xFF143627)
private val MrGoldBorder = Color(0xFFB58D31)
private val MrCanvasBg = Color(0xFFF5F3EC)
private val MrCardBorder = Color(0xFFD6DDD4)
private val MrSoftGreen = Color(0xFFE7F0EA)
private val MrMutedText = Color(0xFF4A5C53)

@Composable
fun MonthlyReportEditorScreen(
    spec: MonthlyReportFormSpec,
    monthKey: String,
    session: OfficerSession,
    employees: List<EmployeeEntity>,
    attendance: List<AttendanceEntity>,
    patrols: List<PatrolSessionEntity>,
    wildlife: List<WildlifeSightingEntity>,
    waterPoints: List<WaterPointEntity>,
    incidents: List<IncidentEntity>,
    onBack: () -> Unit,
    onSavedChanged: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var doc by remember(monthKey, spec.id) {
        mutableStateOf(MonthlyReportStore.loadDocument(context, monthKey, spec.id, session))
    }
    var previewMode by remember { mutableStateOf(false) }
    var activePageIndex by remember(spec.id) { mutableIntStateOf(0) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var previewWebViewRef by remember { mutableStateOf<WebView?>(null) }

    BackHandler { onBack() }

    val pageHtmls = remember(doc, previewMode) {
        if (previewMode) MonthlyReportHtmlBuilder.buildPageHtmls(doc, spec) else emptyList()
    }

    fun persist(next: MonthlyReportDocument, toast: String? = null) {
        doc = next
        MonthlyReportStore.saveDocument(context, next)
        onSavedChanged()
        if (toast != null) onShowMessage(toast)
    }

    Scaffold(
        containerColor = MrCanvasBg,
        bottomBar = {
            Surface(
                color = Color.White,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MrCardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportActionButton(
                        label = "PDF (A4)",
                        icon = Icons.Filled.PictureAsPdf,
                        enabled = !isExporting,
                        containerColor = MrDeepGreen,
                        contentColor = Color.White,
                        testTag = "mr_export_pdf_btn",
                        modifier = Modifier.weight(1f)
                    ) {
                        persist(doc)
                        isExporting = true
                        MonthlyReportExportEngine.exportPdfA4(context, doc, spec) { _, msg ->
                            isExporting = false
                            onShowMessage(msg)
                        }
                    }
                    ExportActionButton(
                        label = "PNG ફોટો",
                        icon = Icons.Filled.Image,
                        enabled = !isExporting,
                        containerColor = MrSoftGreen,
                        contentColor = MrDeepGreen,
                        testTag = "mr_export_png_btn",
                        modifier = Modifier.weight(1f)
                    ) {
                        persist(doc)
                        isExporting = true
                        MonthlyReportExportEngine.exportPngPages(context, doc, spec) { _, msg ->
                            isExporting = false
                            onShowMessage(msg)
                        }
                    }
                    ExportActionButton(
                        label = "પ્રિન્ટ/ઝેરોક્ષ",
                        icon = Icons.Filled.Print,
                        enabled = !isExporting,
                        containerColor = MrGoldBorder,
                        contentColor = Color.White,
                        testTag = "mr_export_print_btn",
                        modifier = Modifier.weight(1f)
                    ) {
                        persist(doc)
                        MonthlyReportExportEngine.printXeroxA4(
                            context = context,
                            existingWebView = if (previewMode) previewWebViewRef else null,
                            doc = doc,
                            spec = spec,
                            onError = onShowMessage
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Sticky Deep Forest Green Header + 2.dp Heritage Gold Border
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MrDeepGreen)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("mr_editor_back_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "પાછા જાવ",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = spec.shortTitle,
                            color = Color.White,
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${MonthlyReportCatalog.formatMonthLabelGu(monthKey)} • ${spec.orientation.labelGu}" +
                                if (spec.pageCount > 1) " • ${MonthlyReportCatalog.toGujaratiDigits(spec.pageCount.toString())} પાનાં" else "",
                            color = Color(0xFFD6E4DC),
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            val (filled, count) = MonthlyReportStore.autoFillDocument(
                                context = context,
                                currentDoc = doc,
                                spec = spec,
                                session = session,
                                employees = employees,
                                attendance = attendance,
                                patrols = patrols,
                                wildlife = wildlife,
                                waterPoints = waterPoints,
                                incidents = incidents
                            )
                            persist(
                                filled,
                                if (count > 0) "ઓટો-ભરાયું ($count રેકોર્ડ)" else "આ માસ માટે કોઈ લાઈવ ડેટા મળ્યો નથી"
                            )
                        },
                        modifier = Modifier.testTag("mr_autofill_btn")
                    ) {
                        Icon(
                            Icons.Filled.Autorenew,
                            contentDescription = "ઓટો-ભરો",
                            tint = Color(0xFFF3DC9B)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("mr_editor_menu_btn")
                        ) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = "મેનુ",
                                tint = Color.White
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("સેવ કરો", fontFamily = NotoSansGujaratiFontFamily) },
                                leadingIcon = { Icon(Icons.Filled.Save, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    persist(doc, "રિપોર્ટ સેવ થઈ ગયો")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("ખાલી ફોર્મ રીસેટ કરો", fontFamily = NotoSansGujaratiFontFamily) },
                                leadingIcon = { Icon(Icons.Filled.RestartAlt, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    val blank = MonthlyReportCatalog.createBlankDocument(
                                        spec = spec,
                                        monthKey = monthKey,
                                        defaultBeat = session.assignedBeat,
                                        defaultOfficer = session.displayName,
                                        defaultDesignation = session.role.badgeTitle
                                    )
                                    persist(blank, "ફોર્મ રીસેટ થયું")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("ડ્રાફ્ટ ડીલીટ કરો", color = Color(0xFFB91C1C), fontFamily = NotoSansGujaratiFontFamily) },
                                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = Color(0xFFB91C1C)) },
                                onClick = {
                                    showOverflowMenu = false
                                    showDeleteConfirm = true
                                }
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(MrGoldBorder)
                )
            }

            // Edit / A4 Xerox Preview Toggle Bar + Form 24 Page Chips
            Surface(
                color = Color.White,
                border = BorderStroke(0.5.dp, MrCardBorder)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(MrSoftGreen)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ModeTogglePill(
                            label = "એડિટ કરો",
                            selected = !previewMode,
                            testTag = "mr_mode_edit",
                            modifier = Modifier.weight(1f)
                        ) { previewMode = false }
                        ModeTogglePill(
                            label = "A4 પ્રિવ્યૂ (ઝેરોક્ષ)",
                            selected = previewMode,
                            testTag = "mr_mode_preview",
                            modifier = Modifier.weight(1f)
                        ) {
                            persist(doc)
                            previewMode = true
                        }
                    }
                    if (spec.tables.size > 1 && spec.id == "form_24") {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            spec.tables.forEachIndexed { idx, _ ->
                                val selected = activePageIndex == idx
                                Surface(
                                    onClick = { activePageIndex = idx },
                                    color = if (selected) MrDeepGreen else Color.White,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, if (selected) MrDeepGreen else MrCardBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp)
                                        .testTag("mr_f24_page_$idx")
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                        Text(
                                            text = "પાનું ${MonthlyReportCatalog.toGujaratiDigits((idx + 1).toString())}",
                                            color = if (selected) Color.White else MrDeepGreen,
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isExporting) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MrGoldBorder,
                    trackColor = MrSoftGreen
                )
            }

            if (previewMode) {
                val safeIdx = activePageIndex.coerceIn(0, (pageHtmls.size - 1).coerceAtLeast(0))
                val html = pageHtmls.getOrNull(safeIdx).orEmpty()
                XeroxWebViewPreview(
                    html = html,
                    onWebViewReady = { previewWebViewRef = it },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(8.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Full official title card
                    item(key = "title_card") {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MrCardBorder)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = spec.title,
                                    color = MrDeepGreen,
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EditorMetaField(
                                        label = "ક્રમાંક",
                                        value = doc.kramank,
                                        onChange = { doc = doc.copy(kramank = it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    EditorMetaField(
                                        label = "તારીખ",
                                        value = doc.dateStr,
                                        onChange = { doc = doc.copy(dateStr = it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EditorMetaField(
                                        label = "રાઉન્ડનું નામ",
                                        value = doc.roundName,
                                        onChange = { doc = doc.copy(roundName = it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    EditorMetaField(
                                        label = "રેન્જ",
                                        value = doc.rangeName,
                                        onChange = { doc = doc.copy(rangeName = it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Extra narrative / letter fields
                    if (spec.extraFieldLabels.isNotEmpty()) {
                        item(key = "extra_fields") {
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MrCardBorder)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "ફોર્મની વિગતો / નોંધ",
                                        color = MrDeepGreen,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    spec.extraFieldLabels.forEach { (key, label) ->
                                        OutlinedTextField(
                                            value = doc.fields[key].orEmpty(),
                                            onValueChange = { v ->
                                                doc = doc.copy(fields = doc.fields + (key to v))
                                            },
                                            label = { Text(label, fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.sp) },
                                            textStyle = TextStyle(fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.sp),
                                            modifier = Modifier.fillMaxWidth(),
                                            maxLines = 4
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Spreadsheet tables
                    val tablesToShow = if (spec.id == "form_24") {
                        listOfNotNull(spec.tables.getOrNull(activePageIndex))
                    } else spec.tables

                    tablesToShow.forEach { tSpec ->
                        item(key = "table_${tSpec.id}") {
                            val tData = doc.tables.firstOrNull { it.id == tSpec.id }
                                ?: MonthlyTableData(tSpec.id, emptyList())
                            EditableSpreadsheetCard(
                                tableSpec = tSpec,
                                rows = tData.rows,
                                onRowsChanged = { nextRows ->
                                    val updatedTables = doc.tables.map {
                                        if (it.id == tSpec.id) it.copy(rows = nextRows) else it
                                    }
                                    doc = doc.copy(tables = updatedTables)
                                }
                            )
                        }
                    }

                    item(key = "save_btn_footer") {
                        Button(
                            onClick = { persist(doc, "રિપોર્ટ સેવ થઈ ગયો") },
                            colors = ButtonDefaults.buttonColors(containerColor = MrDeepGreen),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("mr_save_bottom_btn")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("ફેરફાર સેવ કરો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("ડ્રાફ્ટ ડીલીટ કરો?", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold) },
            text = { Text("આ માસનો સેવ કરેલ રિપોર્ટ કાયમ માટે દૂર થઈ જશે.", fontFamily = NotoSansGujaratiFontFamily) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        MonthlyReportStore.deleteDocument(context, monthKey, spec.id)
                        onSavedChanged()
                        onShowMessage("ડ્રાફ્ટ ડીલીટ થયો")
                        onBack()
                    }
                ) {
                    Text("ડીલીટ", color = Color(0xFFB91C1C), fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("રદ કરો", fontFamily = NotoSansGujaratiFontFamily)
                }
            }
        )
    }
}

@Composable
private fun EditableSpreadsheetCard(
    tableSpec: MonthlyTableSpec,
    rows: List<List<String>>,
    onRowsChanged: (List<List<String>>) -> Unit
) {
    val sums = remember(rows, tableSpec) {
        MonthlyReportCatalog.computeColumnSums(tableSpec, rows)
    }
    val hScroll = rememberScrollState()
    val colWidth = when {
        tableSpec.columns.size > 20 -> 72.dp
        tableSpec.columns.size > 12 -> 88.dp
        tableSpec.columns.size > 7 -> 108.dp
        else -> 124.dp
    }

    Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MrCardBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tableSpec.title.ifBlank { "ટેબલ (${MonthlyReportCatalog.toGujaratiDigits(tableSpec.columns.size.toString())} કોલમ)" },
                    color = MrDeepGreen,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f)
                )
                if (tableSpec.fixedRows.isEmpty()) {
                    TextButton(
                        onClick = {
                            val newRow = List(tableSpec.columns.size) { c ->
                                if (c == 0 && tableSpec.id != "jhupda_table" && tableSpec.id != "sign_table" && tableSpec.id != "lion_obs_25") {
                                    (rows.size + 1).toString()
                                } else ""
                            }
                            onRowsChanged(rows + listOf(newRow))
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("mr_add_row_${tableSpec.id}")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = MrDeepGreen)
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("રો ઉમેરો", color = MrDeepGreen, fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
            Text(
                text = "↔ આડું સ્ક્રોલ કરીને બધી કોલમ એડિટ કરો",
                color = MrMutedText,
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            Column(modifier = Modifier.horizontalScroll(hScroll)) {
                // Header Row
                Row(modifier = Modifier.background(MrSoftGreen)) {
                    tableSpec.columns.forEach { colTitle ->
                        Box(
                            modifier = Modifier
                                .width(colWidth)
                                .heightIn(min = 44.dp)
                                .border(0.6.dp, Color(0xFF2E473B))
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = colTitle,
                                color = MrDeepGreen,
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    if (tableSpec.fixedRows.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .width(48.dp)
                                .heightIn(min = 44.dp)
                                .border(0.6.dp, Color(0xFF2E473B)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "કાઢો", tint = MrDeepGreen, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                // Data Rows
                rows.forEachIndexed { rIdx, row ->
                    Row {
                        tableSpec.columns.indices.forEach { cIdx ->
                            val cellVal = row.getOrNull(cIdx).orEmpty()
                            Box(
                                modifier = Modifier
                                    .width(colWidth)
                                    .heightIn(min = 42.dp)
                                    .border(0.5.dp, Color(0xFFCBD5CE))
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                BasicTextField(
                                    value = cellVal,
                                    onValueChange = { updated ->
                                        val mutableRows = rows.toMutableList()
                                        val mutableRow = row.toMutableList()
                                        while (mutableRow.size <= cIdx) mutableRow.add("")
                                        mutableRow[cIdx] = updated
                                        mutableRows[rIdx] = mutableRow
                                        onRowsChanged(mutableRows)
                                    },
                                    textStyle = TextStyle(
                                        color = Color.Black,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 12.sp
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        if (tableSpec.fixedRows.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .width(48.dp)
                                    .heightIn(min = 42.dp)
                                    .border(0.5.dp, Color(0xFFCBD5CE))
                                    .clickable {
                                        if (rows.size > 1) {
                                            onRowsChanged(rows.filterIndexed { i, _ -> i != rIdx })
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = "રો ડીલીટ કરો",
                                    tint = Color(0xFFB91C1C),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                // Auto-sum Total Row (`કુલ :-`)
                if (tableSpec.hasTotalRow) {
                    Row(modifier = Modifier.background(Color(0xFFF3EFE4))) {
                        tableSpec.columns.indices.forEach { cIdx ->
                            val txt = when {
                                cIdx == 0 && cIdx in tableSpec.numericSumCols -> "કુલ:${MonthlyReportCatalog.formatSum(sums[0] ?: 0.0)}"
                                cIdx == 0 -> "કુલ :-"
                                cIdx in tableSpec.numericSumCols -> MonthlyReportCatalog.formatSum(sums[cIdx] ?: 0.0)
                                else -> ""
                            }
                            Box(
                                modifier = Modifier
                                    .width(colWidth)
                                    .heightIn(min = 38.dp)
                                    .border(0.8.dp, Color.Black)
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = txt,
                                    color = Color.Black,
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        if (tableSpec.fixedRows.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .width(48.dp)
                                    .heightIn(min = 38.dp)
                                    .border(0.8.dp, Color.Black)
                            )
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun XeroxWebViewPreview(
    html: String,
    onWebViewReady: (WebView) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color.Black),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.WHITE)
                    settings.javaScriptEnabled = false
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    onWebViewReady(this)
                }
            },
            update = { webView ->
                onWebViewReady(webView)
                webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun EditorMetaField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontFamily = NotoSansGujaratiFontFamily, fontSize = 11.sp) },
        singleLine = true,
        textStyle = TextStyle(fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.sp),
        modifier = modifier
    )
}

@Composable
private fun ModeTogglePill(
    label: String,
    selected: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) MrDeepGreen else Color.Transparent,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.heightIn(min = 42.dp).testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = label,
                color = if (selected) Color.White else MrDeepGreen,
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ExportActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
        modifier = modifier.heightIn(min = 48.dp).testTag(testTag)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
