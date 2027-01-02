package com.example.ui.forreport

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.IncidentEntity
import com.example.data.model.AccessLevel
import com.example.data.preferences.OfficerSession
import com.example.ui.tasks.OfficialPageHeader
import com.example.ui.theme.NotoSansGujaratiFontFamily
import com.example.util.DateTimeHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Redesigned official hub for BOTH `પ્રાથમિક ઘટના` and `મંડળી અધિકૃત FOR`
 * (renamed from `અધિકૃત POR`).
 * - Shares the exact same 11-point OfficialForFormScreen
 * - Strict RBAC: `FOR માં બદલો` visible & executable ONLY for Super Admin / Admin
 * - Crisp A4 2-page PDF and 2 separate high-res PNG downloads
 */
@Composable
fun OfficialForHubScreen(
    session: OfficerSession,
    incidents: List<IncidentEntity>,
    accessLevel: AccessLevel,
    currentUserId: String,
    onBack: () -> Unit,
    onSaveIncident: (IncidentEntity) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val canConvert = remember(accessLevel) { canConvertToOfficialFor(accessLevel) }

    var activeCategory by remember { mutableStateOf(FOR_CATEGORY_PRELIMINARY) }
    var searchQuery by remember { mutableStateOf("") }
    var editingRecord by remember { mutableStateOf<OfficialForRecord?>(null) }
    var convertCandidate by remember { mutableStateOf<OfficialForRecord?>(null) }
    var previewRecord by remember { mutableStateOf<OfficialForRecord?>(null) }
    var localVersion by remember { mutableIntStateOf(0) }

    BackHandler {
        when {
            editingRecord != null -> editingRecord = null
            else -> onBack()
        }
    }

    val allRecords = remember(incidents, session, localVersion) {
        OfficialForStore.mergeWithIncidents(context, incidents, session)
    }
    val prelimCount = remember(allRecords) { allRecords.count { it.recordCategory == FOR_CATEGORY_PRELIMINARY } }
    val officialCount = remember(allRecords) { allRecords.count { it.recordCategory == FOR_CATEGORY_OFFICIAL } }

    val filteredRecords = remember(allRecords, activeCategory, searchQuery) {
        val cat = allRecords.filter { it.recordCategory == activeCategory }
        val q = searchQuery.trim()
        if (q.isBlank()) cat
        else cat.filter { r ->
            r.displayGunaNo().contains(q, ignoreCase = true) ||
                r.primaryOffenceLabel().contains(q, ignoreCase = true) ||
                r.compSurveyNo.contains(q, ignoreCase = true) ||
                r.beatName.contains(q, ignoreCase = true) ||
                r.suspectName.contains(q, ignoreCase = true) ||
                r.description.contains(q, ignoreCase = true)
        }
    }

    if (editingRecord != null) {
        OfficialForFormScreen(
            initialRecord = editingRecord!!,
            onBack = { editingRecord = null },
            onSave = { updated ->
                OfficialForStore.saveRecord(context, updated)
                onSaveIncident(updated.toIncidentEntity(currentUserId))
                localVersion++
                editingRecord = null
                onShowMessage(
                    if (updated.isOfficialFor) "મંડળી અધિકૃત FOR સાચવવામાં આવ્યું."
                    else "પ્રાથમિક ઘટના સાચવવામાં આવી."
                )
            },
            onPreviewAndExport = { draft ->
                OfficialForStore.saveRecord(context, draft)
                localVersion++
                previewRecord = draft
            },
            onShowMessage = onShowMessage
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ForCanvasBg)
        ) {
            // Sticky Header with zero dead space below status bar
            OfficialPageHeader(
                title = if (activeCategory == FOR_CATEGORY_OFFICIAL) "મંડળી અધિકૃત FOR" else "પ્રાથમિક ઘટના",
                subtitle = FOR_HEADER_SUBTITLE,
                onBack = onBack,
                backTestTag = "for_hub_back_btn"
            )

            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 92.dp + navBottom),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Uniform 2-Tab Pill Switcher
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ForCardWhite,
                        border = BorderStroke(1.dp, ForCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ForCategoryTab(
                                label = "પ્રાથમિક ઘટના",
                                count = prelimCount,
                                selected = activeCategory == FOR_CATEGORY_PRELIMINARY,
                                tag = "filter_preliminary_incidents",
                                onClick = { activeCategory = FOR_CATEGORY_PRELIMINARY },
                                modifier = Modifier.weight(1f)
                            )
                            ForCategoryTab(
                                label = "મંડળી અધિકૃત FOR",
                                count = officialCount,
                                selected = activeCategory == FOR_CATEGORY_OFFICIAL,
                                tag = "filter_official_for",
                                onClick = { activeCategory = FOR_CATEGORY_OFFICIAL },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Primary Create Button
                item {
                    Button(
                        onClick = {
                            editingRecord = OfficialForRecord.newDraft(
                                session = session,
                                category = if (activeCategory == FOR_CATEGORY_OFFICIAL && canConvert) FOR_CATEGORY_OFFICIAL else FOR_CATEGORY_PRELIMINARY,
                                uid = currentUserId
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ForDeepForest, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("add_incident_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (activeCategory == FOR_CATEGORY_OFFICIAL && canConvert) {
                                "નવું મંડળી અધિકૃત FOR નોંધો"
                            } else {
                                "નવી પ્રાથમિક ઘટના નોંધો"
                            },
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }

                // Search Bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = ForHeaderGreen) },
                        placeholder = {
                            Text(
                                "ગુના નં., ગુના પ્રકાર, બીટ કે તહોમતદાર શોધો...",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 13.sp,
                                color = ForMutedText.copy(alpha = 0.7f)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = ForCardWhite,
                            unfocusedContainerColor = ForCardWhite,
                            focusedBorderColor = ForHeaderGreen,
                            unfocusedBorderColor = ForCardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("incident_search_input")
                    )
                }

                if (filteredRecords.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ForCardWhite,
                            border = BorderStroke(1.dp, ForCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp, horizontal = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.Gavel, contentDescription = null, tint = ForHeaderGreen, modifier = Modifier.size(40.dp))
                                Text(
                                    text = if (activeCategory == FOR_CATEGORY_OFFICIAL) {
                                        "કોઈ મંડળી અધિકૃત FOR નથી"
                                    } else {
                                        "કોઈ પ્રાથમિક ઘટના નથી"
                                    },
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = ForDeepForest
                                )
                                Text(
                                    text = "11-મુદ્દાના સત્તાવાર વન ગુનાનો પ્રથમ અહેવાલ (સ્થળ પ્રત) બનાવો અને A4 PDF અથવા 2 અલગ PNG તરીકે ડાઉનલોડ કરો.",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 12.5.sp,
                                    color = ForMutedText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(filteredRecords, key = { it.id }) { rec ->
                        OfficialForRecordCard(
                            rec = rec,
                            showConvertButton = rec.recordCategory == FOR_CATEGORY_PRELIMINARY && canConvert,
                            onEdit = { editingRecord = rec },
                            onPreview = { previewRecord = rec },
                            onDownloadPdf = {
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        OfficialForExportEngine.exportTwoPagePdf(context, rec, shareNow = true)
                                    }
                                    res.onSuccess {
                                        onShowMessage("PDF (2 પાનાં) તૈયાર થઈ ગઈ છે.")
                                    }.onFailure {
                                        onShowMessage("PDF બનાવવામાં ભૂલ: ${it.message}")
                                    }
                                }
                            },
                            onDownloadPng = {
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        OfficialForExportEngine.exportTwoPngImages(context, rec, shareNow = true)
                                    }
                                    res.onSuccess {
                                        onShowMessage("2 અલગ PNG ફોટો સેવ અને શેર માટે તૈયાર છે.")
                                    }.onFailure {
                                        onShowMessage("PNG બનાવવામાં ભૂલ: ${it.message}")
                                    }
                                }
                            },
                            onConvertToFor = { convertCandidate = rec }
                        )
                    }
                }
            }
        }
    }

    // Strict RBAC Conversion Confirmation Dialog (Admin / Super Admin only)
    convertCandidate?.let { candidate ->
        AlertDialog(
            onDismissRequest = { convertCandidate = null },
            containerColor = ForCardWhite,
            title = {
                Text(
                    "મંડળી અધિકૃત FOR માં બદલો?",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = ForDeepForest
                )
            },
            text = {
                Text(
                    "આ પ્રાથમિક ઘટના (${candidate.displayGunaNo()}) ના તમામ 11 મુદ્દા, ફોટોગ્રાફ, GPS કોઓર્ડિનેટ્સ અને સહી સીધા 'મંડળી અધિકૃત FOR' માં રૂપાંતરિત થશે અને આપનું નામ (${session.displayName.ifBlank { accessLevel.gujaratiTitle }}) મંજૂરી સ્ટેમ્પ તરીકે નોંધાશે.",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 13.5.sp,
                    color = ForMutedText
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val approver = session.displayName.ifBlank { accessLevel.gujaratiTitle }
                        val stampTime = "${DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso())} • ${DateTimeHelper.currentTime()}"
                        val converted = candidate.copy(
                            recordCategory = FOR_CATEGORY_OFFICIAL,
                            gunaNumber = candidate.gunaNumber.ifBlank {
                                "FOR-${DateTimeHelper.todayIso().replace("-", "")}-${candidate.id.takeLast(4).uppercase()}"
                            },
                            approvedBy = "$approver (${accessLevel.shortLabel})",
                            approvedAt = stampTime,
                            convertedFromId = candidate.id,
                            updatedAtMillis = System.currentTimeMillis()
                        )
                        OfficialForStore.saveRecord(context, converted)
                        onSaveIncident(converted.toIncidentEntity(currentUserId))
                        localVersion++
                        convertCandidate = null
                        activeCategory = FOR_CATEGORY_OFFICIAL
                        onShowMessage("સફળતાપૂર્વક મંડળી અધિકૃત FOR માં રૂપાંતરિત થઈ ગયું.")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ForDeepForest, contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("FOR માં બદલો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { convertCandidate = null }) {
                    Text("રદ કરો", fontFamily = NotoSansGujaratiFontFamily, color = ForMutedText)
                }
            }
        )
    }

    // Exact A4 2-Page Preview & Export Dialog
    previewRecord?.let { rec ->
        OfficialForPreviewDialog(
            rec = rec,
            onDismiss = { previewRecord = null },
            onShowMessage = onShowMessage
        )
    }
}

@Composable
private fun ForCategoryTab(
    label: String,
    count: Int,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) ForDeepForest else Color.Transparent,
        modifier = modifier
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 12.sp,
                color = if (selected) Color.White else ForDeepForest,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(5.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) ForHeritageGold else ForCanvasBg
            ) {
                Text(
                    text = count.toString(),
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = if (selected) Color.White else ForDeepForest,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun OfficialForRecordCard(
    rec: OfficialForRecord,
    showConvertButton: Boolean,
    onEdit: () -> Unit,
    onPreview: () -> Unit,
    onDownloadPdf: () -> Unit,
    onDownloadPng: () -> Unit,
    onConvertToFor: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ForCardWhite,
        border = BorderStroke(1.dp, ForCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPreview)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ગુના નં: ${rec.displayGunaNo()}",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = ForDeepForest,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = when {
                        rec.isOfficialFor && rec.approvedBy.isNotBlank() -> ForApprovedBg
                        rec.isOfficialFor -> ForDeepForest
                        else -> ForPendingBg
                    }
                ) {
                    Text(
                        text = when {
                            rec.isOfficialFor && rec.approvedBy.isNotBlank() -> "મંજૂર / રૂપાંતરિત"
                            rec.isOfficialFor -> "અધિકૃત FOR"
                            else -> "પ્રાથમિક ઘટના (પેન્ડિંગ)"
                        },
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        color = when {
                            rec.isOfficialFor && rec.approvedBy.isNotBlank() -> ForApprovedText
                            rec.isOfficialFor -> Color.White
                            else -> ForPendingText
                        },
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = rec.primaryOffenceLabel(),
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                color = ForHeaderGreen
            )

            Text(
                text = "તા. ${rec.dateDmy} • ${rec.offenceTime}  |  બીટ: ${rec.beatName.ifBlank { rec.headerBeat.ifBlank { "-" } }}",
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 12.sp,
                color = ForMutedText
            )

            if (rec.description.isNotBlank()) {
                Text(
                    text = rec.description,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 12.5.sp,
                    color = ForDeepForest.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (rec.isOfficialFor && rec.approvedBy.isNotBlank()) {
                Text(
                    text = "મંજૂર: ${rec.approvedBy} (${rec.approvedAt})",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 11.sp,
                    color = ForApprovedText,
                    fontWeight = FontWeight.Medium
                )
            }

            HorizontalDivider(thickness = 1.dp, color = ForCardBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, ForCardBorder),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, tint = ForDeepForest, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("એડિટ", fontFamily = NotoSansGujaratiFontFamily, fontSize = 11.5.sp, color = ForDeepForest, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onDownloadPdf,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, ForHeaderGreen),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                ) {
                    Text("📄 PDF", fontFamily = NotoSansGujaratiFontFamily, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ForHeaderGreen, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onDownloadPng,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, ForHeritageGold),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                ) {
                    Text("🖼️ 2 PNG", fontFamily = NotoSansGujaratiFontFamily, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ForDeepForest, maxLines = 1)
                }
            }

            // STRICT RBAC: Visible ONLY for Admin / Super Admin on PRELIMINARY records
            if (showConvertButton) {
                Button(
                    onClick = onConvertToFor,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ForDeepForest, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("convert_to_for_btn_${rec.id}")
                ) {
                    Icon(Icons.Filled.Verified, contentDescription = null, tint = Color(0xFFEBD17E), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "FOR માં બદલો (મંડળી અધિકૃત FOR)",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun OfficialForPreviewDialog(
    rec: OfficialForRecord,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var page1Bmp by remember(rec) { mutableStateOf<Bitmap?>(null) }
    var page2Bmp by remember(rec) { mutableStateOf<Bitmap?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    LaunchedEffect(rec) {
        withContext(Dispatchers.IO) {
            page1Bmp = OfficialForExportEngine.renderPage1Bitmap(context, rec)
            page2Bmp = OfficialForExportEngine.renderPage2Bitmap(context, rec)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            page1Bmp?.recycle()
            page2Bmp?.recycle()
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ForCanvasBg)
        ) {
            OfficialPageHeader(
                title = "A4 દસ્તાવેજ પ્રિવ્યૂ",
                subtitle = "ગુના નં. ${rec.displayGunaNo()} • 2 પાનાં",
                onBack = onDismiss
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (page1Bmp == null || page2Bmp == null) {
                    Spacer(Modifier.height(60.dp))
                    CircularProgressIndicator(color = ForDeepForest)
                    Text("A4 દસ્તાવેજ તૈયાર થઈ રહ્યો છે...", fontFamily = NotoSansGujaratiFontFamily, color = ForDeepForest)
                } else {
                    Text("પાનું 1 — મુદ્દા (૧) થી (૬)", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ForDeepForest)
                    Image(
                        bitmap = page1Bmp!!.asImageBitmap(),
                        contentDescription = "FOR પાનું 1",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ForCardBorder, RoundedCornerShape(6.dp))
                            .background(Color.White)
                    )
                    Text("પાનું 2 — મુદ્દા (૭) થી (૧૧) અને સહી", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ForDeepForest)
                    Image(
                        bitmap = page2Bmp!!.asImageBitmap(),
                        contentDescription = "FOR પાનું 2",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ForCardBorder, RoundedCornerShape(6.dp))
                            .background(Color.White)
                    )
                }
            }

            Surface(
                color = ForCardWhite,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (isExporting) return@Button
                            scope.launch {
                                isExporting = true
                                val res = withContext(Dispatchers.IO) {
                                    OfficialForExportEngine.exportTwoPagePdf(context, rec, shareNow = true)
                                }
                                isExporting = false
                                res.onSuccess { onShowMessage("📄 PDF ડાઉનલોડ / શેર માટે તૈયાર છે.") }
                                    .onFailure { onShowMessage("PDF ભૂલ: ${it.message}") }
                            }
                        },
                        enabled = !isExporting,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ForDeepForest, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("for_export_pdf_btn")
                    ) {
                        Text("📄 PDF ડાઉનલોડ (2 પાનાં)", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            if (isExporting) return@OutlinedButton
                            scope.launch {
                                isExporting = true
                                val res = withContext(Dispatchers.IO) {
                                    OfficialForExportEngine.exportTwoPngImages(context, rec, shareNow = true)
                                }
                                isExporting = false
                                res.onSuccess { onShowMessage("🖼️ 2 અલગ PNG ફોટો તૈયાર થઈ ગયા છે.") }
                                    .onFailure { onShowMessage("PNG ભૂલ: ${it.message}") }
                            }
                        },
                        enabled = !isExporting,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, ForHeritageGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("for_export_png_btn")
                    ) {
                        Text("🖼️ 2 અલગ ફોટો ડાઉનલોડ (PNG)", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, color = ForDeepForest)
                    }
                }
            }
        }
    }
}
