package com.example.ui.diary

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.example.data.local.DigitalDiaryEntity
import com.example.data.model.ForestCatalogs
import com.example.data.preferences.OfficerSession
import com.example.ui.components.EmptyFieldState
import com.example.ui.components.GujaratiDropdown
import com.example.ui.components.GujaratiVoiceTextField
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.components.safeCenteredModalFooterPadding
import com.example.ui.components.safeModalBackdropPadding
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.DigitalDiaryAttachment
import com.example.util.DigitalDiaryFilter
import com.example.util.DigitalDiaryHelper
import com.example.util.DigitalDiarySourceKind
import com.example.util.ReportAndExportEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private val TabularNumStyle = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

@Composable
fun DigitalDiaryTabContent(
    session: OfficerSession,
    notes: List<DigitalDiaryEntity>,
    onSaveNote: (DigitalDiaryEntity) -> Unit,
    onTogglePin: (DigitalDiaryEntity) -> Unit,
    onDeleteNote: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    headerSlot: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(DigitalDiaryFilter.ALL) }
    var showFormDialog by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<DigitalDiaryEntity?>(null) }
    var deleteConfirmId by remember { mutableStateOf<String?>(null) }
    var pdfExportNote by remember { mutableStateOf<DigitalDiaryEntity?>(null) }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val target = pdfExportNote
        pdfExportNote = null
        if (uri != null && target != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    DigitalDiaryHelper.writeNotePdf(context, out, target)
                }
            }.onSuccess {
                onShowMessage("ડિજિટલ ડાયરી PDF સેવ થઈ ગઈ ✓")
            }.onFailure {
                onShowMessage("PDF બનાવવામાં ભૂલ આવી.")
            }
        }
    }

    val filteredNotes = remember(notes, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase()
        notes
            .filter { note ->
                val source = DigitalDiaryHelper.resolveSourceKind(note)
                val matchesFilter = when (activeFilter) {
                    DigitalDiaryFilter.ALL -> true
                    DigitalDiaryFilter.PINNED -> note.isPinned
                    DigitalDiaryFilter.AUTO -> source.isAuto
                    DigitalDiaryFilter.MANUAL -> !source.isAuto
                    DigitalDiaryFilter.MEDIA -> DigitalDiaryHelper.hasMediaAttachment(note)
                }
                if (!matchesFilter) return@filter false
                if (q.isBlank()) return@filter true
                note.title.lowercase().contains(q) ||
                    note.content.lowercase().contains(q) ||
                    note.beatOrLocation.lowercase().contains(q) ||
                    note.date.lowercase().contains(q) ||
                    DateTimeHelper.formatDisplayDate(note.date).lowercase().contains(q) ||
                    source.badgeLabel.lowercase().contains(q) ||
                    note.authorName.lowercase().contains(q) ||
                    note.attachmentsJson.lowercase().contains(q)
            }
            .sortedWith(
                compareByDescending<DigitalDiaryEntity> { it.isPinned }
                    .thenByDescending { it.date }
                    .thenByDescending { it.updatedAtMillis }
            )
    }

    val pinnedCount = remember(notes) { notes.count { it.isPinned } }
    val autoCount = remember(notes) { notes.count { DigitalDiaryHelper.resolveSourceKind(it).isAuto } }
    val manualCount = remember(notes) { notes.count { !DigitalDiaryHelper.resolveSourceKind(it).isAuto } }
    val mediaCount = remember(notes) { notes.count { DigitalDiaryHelper.hasMediaAttachment(it) } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAF7))
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (headerSlot != null) {
            item { headerSlot() }
        }
        // Primary Action Button
        item {
            Button(
                onClick = {
                    editingNote = null
                    showFormDialog = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("add_digital_diary_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = HeaderRoyalGold)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "નવી ડિજિટલ નોંધ",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        // Search & Filter Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "શબ્દ, તારીખ કે વિષયથી શોધો...",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 13.sp
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = "શોધો", tint = HeaderDeepGreen)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "સાફ કરો")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = HeaderDeepGreen,
                        unfocusedBorderColor = Color(0xFFCBD5E1)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("digital_diary_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val chips = listOf(
                        Triple(DigitalDiaryFilter.ALL, "બધી (${notes.size})", "digital_diary_filter_all"),
                        Triple(DigitalDiaryFilter.PINNED, "મહત્વની (Pinned) ($pinnedCount)", "digital_diary_filter_pinned"),
                        Triple(DigitalDiaryFilter.AUTO, "ઓટો ($autoCount)", "digital_diary_filter_auto"),
                        Triple(DigitalDiaryFilter.MANUAL, "મેન્યુઅલ ($manualCount)", "digital_diary_filter_manual"),
                        Triple(DigitalDiaryFilter.MEDIA, "ફોટો/PDF ($mediaCount)", "digital_diary_filter_media")
                    )
                    chips.forEach { (filter, label, tag) ->
                        val selected = activeFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { activeFilter = filter },
                            leadingIcon = if (filter == DigitalDiaryFilter.PINNED) {
                                {
                                    Icon(
                                        Icons.Filled.PushPin,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (selected) HeaderRoyalGold else HeaderDeepGreen
                                    )
                                }
                            } else null,
                            label = {
                                Text(
                                    text = label,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HeaderDeepGreen,
                                selectedLabelColor = Color.White,
                                containerColor = Color.White,
                                labelColor = HeaderDeepGreen
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = HeaderDeepGreen.copy(alpha = 0.25f),
                                selectedBorderColor = HeaderRoyalGold
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(tag)
                        )
                    }
                }
            }
        }

        if (filteredNotes.isEmpty()) {
            item {
                EmptyFieldState(
                    icon = Icons.Filled.EditNote,
                    title = if (searchQuery.isBlank() && activeFilter == DigitalDiaryFilter.ALL) "કોઈ ડિજિટલ નોંધ નથી" else "કોઈ મેળ ખાતી નોંધ મળી નથી",
                    subtitle = "શીર્ષક, વોઈસ નોંધ, ફોટા અને PDF અટેચમેન્ટ સાથે સરળતાથી નોંધ સાચવવા '+ નવી ડિજિટલ નોંધ' દબાવો."
                )
            }
        } else {
            items(filteredNotes, key = { it.id }) { note ->
                DigitalDiaryCard(
                    note = note,
                    onTogglePin = { onTogglePin(note) },
                    onEdit = {
                        editingNote = note
                        showFormDialog = true
                    },
                    onDelete = { deleteConfirmId = note.id },
                    onShareWhatsApp = {
                        val msg = DigitalDiaryHelper.generateWhatsAppMessage(note)
                        ReportAndExportEngine.openWhatsAppShare(context, msg)
                        onShowMessage("WhatsApp શેર ખોલ્યું છે.")
                    },
                    onExportPdf = {
                        pdfExportNote = note
                        val safeTitle = note.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "note" }
                        pdfLauncher.launch("DigitalDiary_${note.date}_$safeTitle.pdf")
                    },
                    onOpenAttachment = { att ->
                        openAttachmentFile(context, att, onShowMessage)
                    }
                )
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showFormDialog) {
        DigitalDiaryFormDialog(
            initial = editingNote,
            session = session,
            onDismiss = { showFormDialog = false },
            onSave = { entity ->
                onSaveNote(entity)
                showFormDialog = false
            },
            onShowMessage = onShowMessage
        )
    }

    if (deleteConfirmId != null) {
        AlertDialog(
            onDismissRequest = { deleteConfirmId = null },
            shape = RoundedCornerShape(16.dp),
            icon = { Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = AttAbsentRed) },
            title = {
                Text(
                    "નોંધ કાઢી નાખવાની પુષ્ટિ",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
            },
            text = {
                Text(
                    "શું તમે ખરેખર આ ડિજિટલ નોંધ કાઢી નાખવા માંગો છો? તે ફોન અને ક્લાઉડ બંનેમાંથી દૂર થશે.",
                    fontFamily = GujaratiFontFamily
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteConfirmId?.let(onDeleteNote)
                        deleteConfirmId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AttAbsentRed),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_delete_digital_diary_button")
                ) {
                    Text("હા, કાઢી નાખો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteConfirmId = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("રદ કરો", fontFamily = GujaratiFontFamily)
                }
            }
        )
    }
}

@Composable
private fun DigitalDiaryCard(
    note: DigitalDiaryEntity,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onExportPdf: () -> Unit,
    onOpenAttachment: (DigitalDiaryAttachment) -> Unit
) {
    val attachments = remember(note.attachmentsJson) {
        DigitalDiaryHelper.parseAttachments(note.attachmentsJson)
    }
    val photos = remember(attachments) { attachments.filter { it.kind == "PHOTO" } }
    val pdfs = remember(attachments) { attachments.filter { it.kind == "PDF" } }

    val borderColor = if (note.isPinned) HeaderRoyalGold else HeaderDeepGreen.copy(alpha = 0.22f)
    val headerBg = if (note.isPinned) HeroPillGoldBg.copy(alpha = 0.35f) else HeaderDeepGreen.copy(alpha = 0.06f)

    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (note.isPinned) 1.5.dp else 1.dp, borderColor),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = if (note.isPinned) 3.dp else 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("digital_diary_card_${note.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Meta Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (note.isPinned) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "મહત્વની નોંધ",
                            tint = HeaderDeepGreen,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.CalendarToday,
                            contentDescription = null,
                            tint = HeaderDeepGreen,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = buildString {
                            append(DateTimeHelper.formatDisplayDate(note.date))
                            if (note.time.isNotBlank()) append(" • ${note.time}")
                        },
                        style = TabularNumStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = HeaderDeepGreen,
                        maxLines = 1
                    )
                }

                if (note.beatOrLocation.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White,
                        border = BorderStroke(0.8.dp, HeaderRoyalGold.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = note.beatOrLocation.substringBefore(" ("),
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = HeaderDeepGreen.copy(alpha = 0.12f))

            // Title & Preview Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Source Badge + Author Tag
                val sourceKind = remember(note.id) { DigitalDiaryHelper.resolveSourceKind(note) }
                val (badgeBg, badgeFg, badgeIcon) = when (sourceKind) {
                    DigitalDiarySourceKind.AUTO_PATROL -> Triple(Color(0xFF0B3624), Color(0xFFEBD17E), Icons.Filled.Route)
                    DigitalDiarySourceKind.AUTO_DAILY_DIARY -> Triple(Color(0xFFD4AF37), Color(0xFF0B3624), Icons.Filled.AutoAwesome)
                    DigitalDiarySourceKind.AUTO_GPS_LOG -> Triple(Color(0xFF334155), Color.White, Icons.Filled.AddAPhoto)
                    DigitalDiarySourceKind.MANUAL -> Triple(Color(0xFF64748B), Color.White, Icons.Filled.EditNote)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeBg
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = badgeIcon,
                                contentDescription = sourceKind.badgeLabel,
                                tint = badgeFg,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = sourceKind.badgeLabel,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeFg,
                                maxLines = 1
                            )
                        }
                    }
                    if (note.authorName.isNotBlank()) {
                        Text(
                            text = note.authorName,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFF475569),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }

                Text(
                    text = note.title.ifBlank { "(શીર્ષક વગરની નોંધ)" },
                    fontFamily = GujaratiFontFamily,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (note.content.isNotBlank()) {
                    Text(
                        text = note.content,
                        fontFamily = GujaratiFontFamily,
                        fontSize = 13.sp,
                        color = HrmsExecSlateDark,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 19.sp
                    )
                }

                if (photos.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        photos.forEach { photo ->
                            if (photo.localPath.isNotBlank() && File(photo.localPath).exists()) {
                                Box(
                                    modifier = Modifier
                                        .size(66.dp)
                                        .clickable { onOpenAttachment(photo) }
                                ) {
                                    PhotoPreviewThumb(photo.localPath, photo.name)
                                }
                            } else {
                                AssistChip(
                                    onClick = { onOpenAttachment(photo) },
                                    label = { Text(photo.name.take(18), maxLines = 1) },
                                    leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }

                if (pdfs.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        pdfs.forEach { pdf ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = HrmsExecBg,
                                border = BorderStroke(0.8.dp, HeaderDeepGreen.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { onOpenAttachment(pdf) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = HeaderSosRed, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = pdf.name,
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontSize = 12.sp,
                                        color = HrmsExecSlateDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    val sz = DigitalDiaryHelper.formatSize(pdf.sizeBytes)
                                    if (sz.isNotBlank()) {
                                        Text(
                                            text = sz,
                                            style = TabularNumStyle.copy(fontSize = 11.sp),
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Sync status badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val synced = note.syncStatus == "SYNCED"
                    Icon(
                        imageVector = if (synced) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                        contentDescription = null,
                        tint = if (synced) Color(0xFF15803D) else Color(0xFFB45309),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (synced) "ક્લાઉડમાં સિંક થયેલ" else "ફોનમાં સેવ (સિંક બાકી)",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 10.5.sp,
                        color = if (synced) Color(0xFF15803D) else Color(0xFFB45309)
                    )
                }
            }

            // Bottom Action Bar (48.dp touch targets)
            HorizontalDivider(color = Color(0xFFE2E8F0))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF8FAFC))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(onClick = onTogglePin, modifier = Modifier.testTag("pin_digital_diary_${note.id}")) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = if (note.isPinned) "અનપિન" else "પિન",
                        tint = if (note.isPinned) HeaderRoyalGold else Color(0xFF64748B)
                    )
                }
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("edit_digital_diary_${note.id}")
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = HeaderDeepGreen)
                    Spacer(Modifier.width(4.dp))
                    Text("એડિટ", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen, fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("delete_digital_diary_${note.id}")
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = HeaderSosRed)
                    Spacer(Modifier.width(4.dp))
                    Text("ડિલીટ", fontFamily = GujaratiFontFamily, color = HeaderSosRed, fontWeight = FontWeight.SemiBold)
                }
                IconButton(onClick = onShareWhatsApp, modifier = Modifier.testTag("whatsapp_digital_diary_${note.id}")) {
                    Icon(Icons.Filled.Share, contentDescription = "WhatsApp શેર", tint = Color(0xFF1E8E4B))
                }
                IconButton(onClick = onExportPdf, modifier = Modifier.testTag("pdf_digital_diary_${note.id}")) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = "PDF સેવ / શેર", tint = HeaderDeepGreen)
                }
            }
        }
    }
}

@Composable
internal fun DigitalDiaryFormDialog(
    initial: DigitalDiaryEntity?,
    session: OfficerSession,
    onDismiss: () -> Unit,
    onSave: (DigitalDiaryEntity) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEditing = initial != null
    val noteFolderKey = remember(initial) {
        initial?.id?.takeIf { it.isNotBlank() } ?: "draft_${UUID.randomUUID().toString().take(8)}"
    }

    var date by remember(initial) { mutableStateOf(initial?.date?.ifBlank { DateTimeHelper.todayIso() } ?: DateTimeHelper.todayIso()) }
    var time by remember(initial) { mutableStateOf(initial?.time?.ifBlank { DateTimeHelper.currentTime() } ?: DateTimeHelper.currentTime()) }
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var beatOrLocation by remember(initial) { mutableStateOf(initial?.beatOrLocation?.ifBlank { session.assignedBeat } ?: session.assignedBeat) }
    var content by remember(initial) { mutableStateOf(initial?.content.orEmpty()) }
    var isPinned by remember(initial) { mutableStateOf(initial?.isPinned ?: false) }
    var attachments by remember(initial) {
        mutableStateOf(DigitalDiaryHelper.parseAttachments(initial?.attachmentsJson.orEmpty()))
    }
    var isCopyingFiles by remember { mutableStateOf(false) }

    val multiPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            isCopyingFiles = true
            scope.launch {
                val added = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        DigitalDiaryHelper.copyUriToLocalAttachment(context, uri, "PHOTO", noteFolderKey)
                    }
                }
                attachments = attachments + added
                isCopyingFiles = false
                if (added.isNotEmpty()) {
                    onShowMessage("${added.size} ફોટા ઉમેરાયા ✓")
                }
            }
        }
    }

    val multiPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            isCopyingFiles = true
            scope.launch {
                val added = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        DigitalDiaryHelper.copyUriToLocalAttachment(context, uri, "PDF", noteFolderKey)
                    }
                }
                attachments = attachments + added
                isCopyingFiles = false
                if (added.isNotEmpty()) {
                    onShowMessage("${added.size} PDF ફાઇલ ઉમેરાઈ ✓")
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = SafeModalDialogProperties
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .safeModalBackdropPadding(horizontal = 12.dp, minTop = 16.dp, minBottom = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .fillMaxHeight(0.82f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.40f)),
                color = Color.White,
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Fixed Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HeaderDeepGreen)
                            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isEditing) "ડિજિટલ નોંધ સુધારો" else "નવી ડિજિટલ નોંધ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "ઓફલાઈન + ક્લાઉડ સિંક (ડિજિટલ ડાયરી)",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = HeroPillGoldBg
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(HeaderRoyalGold)
                    )

                    // Scrollable Body
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Date & Time Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = date,
                                onValueChange = { date = it },
                                label = { Text("તારીખ (YYYY-MM-DD)", fontFamily = GujaratiFontFamily, fontSize = 12.sp) },
                                textStyle = TabularNumStyle.copy(fontSize = 13.5.sp),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1.25f).testTag("digital_diary_date_input")
                            )
                            OutlinedTextField(
                                value = time,
                                onValueChange = { time = it },
                                label = { Text("સમય", fontFamily = GujaratiFontFamily, fontSize = 12.sp) },
                                textStyle = TabularNumStyle.copy(fontSize = 13.5.sp),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(0.75f).testTag("digital_diary_time_input")
                            )
                        }

                        // Title / Subject
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("શીર્ષક / વિષય *", fontFamily = GujaratiFontFamily) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("digital_diary_title_input")
                        )

                        // Beat / Location
                        GujaratiDropdown(
                            label = "બીટ / સ્થળ",
                            selectedValue = beatOrLocation,
                            options = ForestCatalogs.beats,
                            onSelected = { beatOrLocation = it }
                        )

                        // Detailed Note with Gujarati Voice Typing Mic
                        GujaratiVoiceTextField(
                            value = content,
                            onValueChange = { content = it },
                            label = "વિગતવાર નોંધ (માઈકથી બોલીને લખો)",
                            singleLine = false,
                            minLines = 4,
                            testTagName = "digital_diary_content_input",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Attachments Section (Multiple Photos & PDFs)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = HrmsExecBg,
                            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "ફોટા / PDF અટેચમેન્ટ (${attachments.size})",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HeaderDeepGreen
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            multiPhotoLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        border = BorderStroke(1.dp, HeaderDeepGreen),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("digital_diary_add_photos_btn")
                                    ) {
                                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp), tint = HeaderDeepGreen)
                                        Spacer(Modifier.width(4.dp))
                                        Text("ફોટા ઉમેરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen, maxLines = 1, fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { multiPdfLauncher.launch(arrayOf("application/pdf")) },
                                        border = BorderStroke(1.dp, HeaderDeepGreen),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("digital_diary_add_pdfs_btn")
                                    ) {
                                        Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp), tint = HeaderDeepGreen)
                                        Spacer(Modifier.width(4.dp))
                                        Text("PDF ઉમેરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen, maxLines = 1, fontSize = 12.sp)
                                    }
                                }

                                if (isCopyingFiles) {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = HeaderDeepGreen
                                    )
                                }

                                attachments.forEach { att ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.White,
                                        border = BorderStroke(0.8.dp, Color(0xFFCBD5E1)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = if (att.kind == "PDF") Icons.Filled.PictureAsPdf else Icons.Filled.Image,
                                                contentDescription = null,
                                                tint = if (att.kind == "PDF") HeaderSosRed else HeaderDeepGreen,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
                                                Text(
                                                    text = att.name,
                                                    fontFamily = HeaderEnglishSansFamily,
                                                    fontSize = 12.sp,
                                                    color = HrmsExecSlateDark,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val sz = DigitalDiaryHelper.formatSize(att.sizeBytes)
                                                if (sz.isNotBlank()) {
                                                    Text(
                                                        text = sz,
                                                        style = TabularNumStyle.copy(fontSize = 10.5.sp),
                                                        color = Color(0xFF64748B)
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = { attachments = attachments.filterNot { it.id == att.id } }
                                            ) {
                                                Icon(Icons.Filled.Close, contentDescription = "દૂર કરો", tint = HeaderSosRed)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Pin to Top Switch
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isPinned) HeroPillGoldBg.copy(alpha = 0.35f) else HrmsExecBg,
                            border = BorderStroke(1.dp, if (isPinned) HeaderRoyalGold else Color(0xFFCBD5E1)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isPinned = !isPinned }
                                .testTag("digital_diary_pin_toggle")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                        tint = if (isPinned) HeaderDeepGreen else Color(0xFF64748B)
                                    )
                                    Column {
                                        Text(
                                            text = "મહત્વની નોંધ (Pin to Top)",
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = HeaderDeepGreen
                                        )
                                        Text(
                                            text = "આ નોંધ હંમેશા યાદીમાં સૌથી ઉપર રહેશે.",
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                }
                                Switch(
                                    checked = isPinned,
                                    onCheckedChange = { isPinned = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = HeaderRoyalGold,
                                        checkedTrackColor = HeaderDeepGreen
                                    )
                                )
                            }
                        }
                    }

                    // Fixed Safe Bottom Footer
                    HorizontalDivider(thickness = 1.dp, color = Color(0xFFE2E8F0))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HrmsExecBg)
                            .safeCenteredModalFooterPadding(horizontal = 14.dp, top = 10.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = HrmsExecSlateDark
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("digital_diary_cancel_button")
                        ) {
                            Text("રદ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                if (title.trim().isBlank()) {
                                    onShowMessage("કૃપા કરીને શીર્ષક / વિષય લખો.")
                                    return@Button
                                }
                                onSave(
                                    DigitalDiaryEntity(
                                        id = initial?.id.orEmpty(),
                                        ownerUid = initial?.ownerUid.orEmpty(),
                                        date = date.trim().ifBlank { DateTimeHelper.todayIso() },
                                        time = time.trim(),
                                        title = title.trim(),
                                        beatOrLocation = beatOrLocation.trim(),
                                        content = content.trim(),
                                        attachmentsJson = DigitalDiaryHelper.encodeAttachments(attachments),
                                        isPinned = isPinned,
                                        authorName = initial?.authorName?.ifBlank { session.displayName } ?: session.displayName,
                                        createdAtMillis = initial?.createdAtMillis ?: System.currentTimeMillis()
                                    )
                                )
                            },
                            enabled = !isCopyingFiles,
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("digital_diary_save_button")
                        ) {
                            Text("સાચવો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

private fun openAttachmentFile(
    context: android.content.Context,
    att: DigitalDiaryAttachment,
    onShowMessage: (String) -> Unit
) {
    val file = att.localPath.takeIf { it.isNotBlank() }?.let { File(it) }
    if (file == null || !file.exists()) {
        onShowMessage("આ ફાઇલ આ ફોનમાં ઉપલબ્ધ નથી.")
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = if (att.kind == "PDF") "application/pdf" else "image/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, att.name))
    }.onFailure {
        onShowMessage("ફાઇલ ખોલવા માટે યોગ્ય એપ મળી નથી.")
    }
}
