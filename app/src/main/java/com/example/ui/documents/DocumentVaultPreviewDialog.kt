package com.example.ui.documents

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.ForestDocumentEntity
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.components.safeCenteredModalFooterPadding
import com.example.ui.components.safeModalBackdropPadding
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.DocumentVaultHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@Composable
fun DocumentVaultPreviewDialog(
    doc: ForestDocumentEntity,
    isDownloading: Boolean,
    onDismiss: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onShowMessage: (String) -> Unit,
    onRetryDownload: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var zoomPhotoPath by remember { mutableStateOf<String?>(null) }
    var showInAppPdfViewer by remember { mutableStateOf(false) }
    var isSavingPdf by remember { mutableStateOf(false) }

    val pdfFile = remember(doc.filePath) {
        doc.filePath.takeIf { it.isNotBlank() && it.endsWith(".pdf", ignoreCase = true) }
            ?.let { File(it) }
            ?.takeIf { it.exists() && it.length() > 0L }
    }
    val localPhotoFiles = remember(doc.photoPathsJson, doc.filePath) {
        buildList {
            addAll(DocumentVaultHelper.parsePhotoPaths(doc.photoPathsJson))
            if (isEmpty() && doc.filePath.isNotBlank() && !doc.filePath.endsWith(".pdf", ignoreCase = true)) {
                add(doc.filePath)
            }
        }.distinct().map { File(it) }.filter { it.exists() && it.length() > 0L }
    }

    val categoryLabel = DocumentVaultHelper.cleanPlainText(DocumentVaultHelper.displayCategory(doc))

    val cloudPdfDownloadUrl = remember(doc.assetSummaryJson, doc.filePath) {
        DocumentVaultHelper.resolvePdfDownloadUrl(doc)
    }
    val hasCloudPdfUrl = cloudPdfDownloadUrl.isNotBlank()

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
            shape = RoundedCornerShape(16.dp),
            color = HrmsExecBg,
            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.40f)),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .fillMaxHeight(0.82f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = HrmsOfficialGreen) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (doc.isPinned) {
                                        Icon(
                                            imageVector = Icons.Filled.PushPin,
                                            contentDescription = "મહત્વનું",
                                            tint = HrmsOfficialGold,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = DocumentVaultHelper.cleanPlainText(doc.title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = categoryLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HrmsOfficialGold
                                )
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                            }
                        }
                        HorizontalDivider(thickness = 2.dp, color = HrmsOfficialGold)
                    }
                }

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isDownloading) {
                        Surface(
                            color = HrmsOfficialGoldSoft,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = HrmsOfficialGreen
                                )
                                Text(
                                    text = "ક્લાઉડમાંથી ફાઇલ/ફોટા ડાઉનલોડ થઈ રહ્યા છે...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = HrmsOfficialGreen,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Metadata card
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, HrmsOfficialGreen.copy(alpha = 0.14f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PreviewMetaRow("શ્રેણી", categoryLabel)
                            if (doc.date.isNotBlank()) PreviewMetaRow("તારીખ", DateTimeHelper.formatDisplayDate(doc.date))
                            if (doc.beat.isNotBlank()) PreviewMetaRow("બીટ / વિસ્તાર", DocumentVaultHelper.cleanPlainText(doc.beat))
                            if (doc.docNumber.isNotBlank()) PreviewMetaRow("પરિપત્ર / ફાઇલ નંબર", DocumentVaultHelper.cleanPlainText(doc.docNumber))
                        }
                    }

                    // PDF Preview Section
                    if (DocumentVaultHelper.hasPdf(doc)) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)),
                            border = BorderStroke(1.dp, Color(0xFFB71C1C).copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PictureAsPdf,
                                        contentDescription = "PDF ફાઇલ",
                                        tint = Color(0xFFB71C1C),
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = doc.pdfName.ifBlank { pdfFile?.name ?: "document.pdf" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF7F0000),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (doc.pdfSizeBytes > 0L) {
                                                "કદ: ${DocumentVaultHelper.formatFileSize(doc.pdfSizeBytes)}"
                                            } else {
                                                "PDF દસ્તાવેજ"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF7F0000).copy(alpha = 0.8f)
                                        )
                                    }
                                }

                                if (pdfFile != null) {
                                    // Row 1: Two equal-width action buttons (48dp height)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Button(
                                            onClick = { showInAppPdfViewer = true },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = HeaderSosRed,
                                                contentColor = Color.White
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("vault_preview_pdf_in_app_btn")
                                        ) {
                                            Icon(Icons.Filled.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "એપમાં ખોલો",
                                                fontFamily = GujaratiFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                        OutlinedButton(
                                            enabled = !isSavingPdf,
                                            onClick = {
                                                isSavingPdf = true
                                                scope.launch {
                                                    val ok = withContext(Dispatchers.IO) {
                                                        DocumentVaultHelper.saveFileToDownloads(
                                                            context = context,
                                                            file = pdfFile,
                                                            mimeType = "application/pdf",
                                                            displayName = doc.pdfName.ifBlank { pdfFile.name }
                                                        )
                                                    }
                                                    isSavingPdf = false
                                                    val feedback = if (ok) {
                                                        "PDF ડાઉનલોડ થઈ ગઈ — Downloads/GujaratForestVault ફોલ્ડરમાં"
                                                    } else {
                                                        "PDF ડાઉનલોડ કરવામાં ભૂલ આવી."
                                                    }
                                                    Toast.makeText(context, feedback, Toast.LENGTH_LONG).show()
                                                    onShowMessage(feedback)
                                                }
                                            },
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = Color.White,
                                                contentColor = HeaderSosRed
                                            ),
                                            border = BorderStroke(1.2.dp, HeaderSosRed),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("vault_download_pdf_btn")
                                        ) {
                                            if (isSavingPdf) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = HeaderSosRed
                                                )
                                            } else {
                                                Icon(Icons.Filled.Download, contentDescription = null, tint = HeaderSosRed, modifier = Modifier.size(16.dp))
                                            }
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "ડાઉનલોડ",
                                                fontFamily = GujaratiFontFamily,
                                                color = HeaderSosRed,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    // Row 2: Full-width matching external-open tab button
                                    OutlinedButton(
                                        onClick = {
                                            if (!DocumentVaultHelper.openPdfExternally(context, pdfFile)) {
                                                onShowMessage("આ ફોનમાં PDF વ્યૂઅર એપ ઉપલબ્ધ નથી.")
                                            }
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = Color.White,
                                            contentColor = HeaderSosRed
                                        ),
                                        border = BorderStroke(1.dp, HeaderSosRed.copy(alpha = 0.70f)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("vault_open_pdf_external_btn")
                                    ) {
                                        Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp), tint = HeaderSosRed)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "અન્ય એપમાં ખોલો",
                                            fontFamily = GujaratiFontFamily,
                                            color = HeaderSosRed,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                } else if (!isDownloading) {
                                    if (!hasCloudPdfUrl) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "આ ફાઈલ ક્લાઉડમાં સિંક થઈ નથી, કૃપા કરીને 'ફેરફાર કરો' માં જઈને ફાઈલ ફરીથી અપલોડ કરો",
                                                fontFamily = GujaratiFontFamily,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                color = Color(0xFF7F0000)
                                            )
                                            OutlinedButton(
                                                onClick = onEdit,
                                                border = BorderStroke(1.dp, HrmsOfficialGreen),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    containerColor = Color.White,
                                                    contentColor = HrmsOfficialGreen
                                                ),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                                    .testTag("vault_missing_cloud_edit_btn")
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "ફેરફાર કરો (ફાઈલ ફરી અપલોડ કરો)",
                                                    fontFamily = GujaratiFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "ક્લાઉડમાંથી PDF ડાઉનલોડ થઈ શકી નથી. કૃપા કરીને ઇન્ટરનેટ ચકાસીને ફરી પ્રયાસ કરો.",
                                                fontFamily = GujaratiFontFamily,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFF7F0000)
                                            )
                                            if (onRetryDownload != null) {
                                                Button(
                                                    onClick = onRetryDownload,
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = HeaderSosRed,
                                                        contentColor = Color.White
                                                    ),
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .testTag("vault_retry_cloud_download_btn")
                                                ) {
                                                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = "ક્લાઉડમાંથી ફરી ડાઉનલોડ કરો",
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

                    // Photos Section
                    if (localPhotoFiles.isNotEmpty()) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, HrmsOfficialGreen.copy(alpha = 0.25f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "જોડેલા ફોટા (${localPhotoFiles.size}) — ઝૂમ કરવા ટેપ કરો",
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = HrmsOfficialGreen
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    localPhotoFiles.forEachIndexed { idx, file ->
                                        PhotoPreviewThumb(
                                            photoPath = file.absolutePath,
                                            contentDescription = "દસ્તાવેજ ફોટો ${idx + 1}",
                                            modifier = Modifier
                                                .size(116.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { zoomPhotoPath = file.absolutePath }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Text Note Section with One-Click Copy
                    if (doc.notes.isNotBlank()) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, HrmsOfficialGold.copy(alpha = 0.55f))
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
                                        text = "લખાણ / વિગત",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = HrmsOfficialGreen
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            DocumentVaultHelper.copyTextToClipboard(
                                                context,
                                                doc.title,
                                                doc.notes
                                            )
                                            onShowMessage("લખાણ કોપી થઈ ગયું!")
                                        },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = HrmsOfficialGoldSoft,
                                            contentColor = HrmsOfficialGreen
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("vault_preview_copy_note_btn")
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Copy", fontWeight = FontWeight.Bold)
                                    }
                                }
                                Text(
                                    text = DocumentVaultHelper.cleanPlainText(doc.notes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Fixed Safe-Area Bottom Modal Action Bar: WhatsApp | Edit | Delete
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onShareWhatsApp,
                                border = BorderStroke(1.dp, HrmsOfficialGreen),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("vault_preview_share_btn")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, tint = HrmsOfficialGreen, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("WhatsApp", fontFamily = HeaderEnglishSansFamily, color = HrmsOfficialGreen, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            Button(
                                onClick = onEdit,
                                colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("vault_preview_edit_btn")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, tint = HrmsOfficialGold, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ફેરફાર કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onDelete,
                                border = BorderStroke(1.dp, HeaderSosRed),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(0.65f)
                                    .height(48.dp)
                                    .testTag("vault_preview_delete_btn")
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "કાઢો", tint = HeaderSosRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
        }
    }

    // Full-Screen Photo Zoom & Download Dialog
    zoomPhotoPath?.let { path ->
        FullScreenZoomPhotoDialog(
            photoPath = path,
            onDismiss = { zoomPhotoPath = null },
            onDownload = {
                scope.launch {
                    val f = File(path)
                    val ok = withContext(Dispatchers.IO) {
                        DocumentVaultHelper.saveFileToDownloads(
                            context = context,
                            file = f,
                            mimeType = "image/jpeg",
                            displayName = f.name
                        )
                    }
                    val msg = if (ok) {
                        "ફોટો ડાઉનલોડ થઈ ગયો — Downloads/GujaratForestVault ફોલ્ડરમાં"
                    } else {
                        "ફોટો સેવ કરવામાં ભૂલ આવી."
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    onShowMessage(msg)
                }
            }
        )
    }

    // In-App PDF Page Viewer using native PdfRenderer (on-demand LazyColumn + Zoom + Page controls)
    if (showInAppPdfViewer && pdfFile != null) {
        InAppPdfRendererDialog(
            pdfFile = pdfFile,
            title = doc.pdfName.ifBlank { doc.title },
            onDismiss = { showInAppPdfViewer = false },
            onOpenExternal = {
                if (!DocumentVaultHelper.openPdfExternally(context, pdfFile)) {
                    val err = "આ ફોનમાં PDF વ્યૂઅર એપ ઉપલબ્ધ નથી."
                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                    onShowMessage(err)
                }
            },
            onDownload = {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        DocumentVaultHelper.saveFileToDownloads(
                            context = context,
                            file = pdfFile,
                            mimeType = "application/pdf",
                            displayName = doc.pdfName.ifBlank { pdfFile.name }
                        )
                    }
                    val msg = if (ok) {
                        "PDF ડાઉનલોડ થઈ ગઈ — Downloads/GujaratForestVault ફોલ્ડરમાં"
                    } else {
                        "PDF ડાઉનલોડ કરવામાં ભૂલ આવી."
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    onShowMessage(msg)
                }
            }
        )
    }
}

@Composable
private fun PreviewMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = HrmsOfficialGreen,
            modifier = Modifier.weight(0.6f)
        )
    }
}

@Composable
private fun FullScreenZoomPhotoDialog(
    photoPath: String,
    onDismiss: () -> Unit,
    onDownload: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val bitmap by produceState<Bitmap?>(initialValue = null, photoPath) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(photoPath) }.getOrNull()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .safeDrawingPadding()
        ) {
            bitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "ઝૂમ કરેલો ફોટો",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 5f)
                                scale = newScale
                                offset = if (newScale > 1f) offset + pan else Offset.Zero
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
            } ?: CircularProgressIndicator(
                color = HrmsOfficialGold,
                modifier = Modifier.align(Alignment.Center)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                }
                Text(
                    text = "ડબલ-ટેપ કે પિંચ કરીને ઝૂમ કરો",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
                IconButton(onClick = onDownload) {
                    Icon(Icons.Filled.Download, contentDescription = "ફોટો ડાઉનલોડ કરો", tint = HrmsOfficialGold)
                }
            }
        }
    }
}

private class PdfRendererHolder(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer
) {
    private val mutex = Mutex()
    @Volatile
    private var closed = false
    val pageCount: Int = renderer.pageCount

    suspend fun renderPage(index: Int, targetWidthPx: Int = 1280): Bitmap? {
        if (closed || index < 0 || index >= pageCount) return null
        return mutex.withLock {
            if (closed) return@withLock null
            withContext(Dispatchers.IO) {
                runCatching {
                    renderer.openPage(index).use { page ->
                        val scale = (targetWidthPx.toFloat() / page.width.coerceAtLeast(1)).coerceIn(1f, 2.5f)
                        val w = (page.width * scale).roundToInt().coerceAtLeast(1)
                        val h = (page.height * scale).roundToInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }.getOrNull()
            }
        }
    }

    fun close() {
        if (!closed) {
            closed = true
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }
}

@Composable
private fun PdfPageLazyItem(
    holder: PdfRendererHolder,
    pageIndex: Int,
    totalPages: Int,
    scale: Float
) {
    val renderWidth = remember(scale) {
        when {
            scale >= 2.2f -> 1800
            scale >= 1.5f -> 1500
            else -> 1280
        }
    }
    val bitmap by produceState<Bitmap?>(initialValue = null, holder, pageIndex, renderWidth) {
        value = holder.renderPage(pageIndex, renderWidth)
    }

    DisposableEffect(bitmap) {
        val current = bitmap
        onDispose {
            if (current != null && !current.isRecycled) {
                current.recycle()
            }
        }
    }

    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val currentBmp = bitmap
            if (currentBmp != null && !currentBmp.isRecycled) {
                Image(
                    bitmap = currentBmp.asImageBitmap(),
                    contentDescription = "PDF પાનું ${pageIndex + 1}",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .background(Color(0xFFF8FAFC)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = HrmsOfficialGreen,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = "પાનું ${pageIndex + 1} લોડ થઈ રહ્યું છે...",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = HrmsOfficialGreen
                        )
                    }
                }
            }
            HorizontalDivider(color = Color(0xFFE2E8F0))
            Text(
                text = "પાનું ${pageIndex + 1} / $totalPages",
                fontFamily = GujaratiFontFamily,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = HrmsOfficialGreen,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun InAppPdfRendererDialog(
    pdfFile: File,
    title: String,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onDownload: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var loadError by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }

    val holder by produceState<PdfRendererHolder?>(initialValue = null, pdfFile.absolutePath) {
        loadError = false
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                if (renderer.pageCount <= 0) {
                    renderer.close()
                    pfd.close()
                    null
                } else {
                    PdfRendererHolder(pfd, renderer)
                }
            }.getOrNull()
        }
        if (opened == null) {
            loadError = true
        }
        value = opened
    }

    DisposableEffect(holder) {
        val current = holder
        onDispose {
            current?.close()
        }
    }

    val totalPages = holder?.pageCount ?: 0
    val currentPageIndex by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF1E293B))
                .navigationBarsPadding()
        ) {
            // Top Toolbar
            Surface(color = HrmsOfficialGreen, shadowElevation = 4.dp) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                fontFamily = GujaratiFontFamily,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    loadError -> "લોડ કરી શકાઈ નથી"
                                    holder == null -> "લોડ થઈ રહ્યું છે..."
                                    else -> "પાનું ${currentPageIndex + 1} / $totalPages • ઝૂમ ${(scale * 100).roundToInt()}%"
                                },
                                fontFamily = GujaratiFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = HrmsOfficialGold
                            )
                        }
                        IconButton(
                            onClick = onOpenExternal,
                            modifier = Modifier.testTag("pdf_viewer_open_external_btn")
                        ) {
                            Icon(Icons.Filled.OpenInNew, contentDescription = "અન્ય એપમાં ખોલો", tint = Color.White)
                        }
                        IconButton(
                            enabled = !isSaving,
                            onClick = {
                                isSaving = true
                                onDownload()
                                scope.launch {
                                    kotlinx.coroutines.delay(900)
                                    isSaving = false
                                }
                            },
                            modifier = Modifier.testTag("pdf_viewer_download_btn")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    color = HrmsOfficialGold,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(Icons.Filled.Download, contentDescription = "PDF ડાઉનલોડ કરો", tint = HrmsOfficialGold)
                            }
                        }
                    }
                    HorizontalDivider(thickness = 2.dp, color = HrmsOfficialGold)
                }
            }

            // Main Viewer Body
            when {
                holder == null && !loadError -> {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = HrmsOfficialGold)
                            Text("PDF લોડ થઈ રહી છે...", fontFamily = GujaratiFontFamily, color = Color.White)
                        }
                    }
                }
                loadError || holder == null -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            border = BorderStroke(1.2.dp, HeaderSosRed.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = HeaderSosRed, modifier = Modifier.size(48.dp))
                                Text(
                                    text = "આ PDF એપમાં લોડ કરી શકાઈ નથી.",
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = HrmsExecSlateDark
                                )
                                Text(
                                    text = "ફાઇલ અન્ય PDF વ્યૂઅર એપમાં સુરક્ષિત રીતે ખોલો અથવા ડાઉનલોડ કરો.",
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF475569)
                                )
                                Button(
                                    onClick = onOpenExternal,
                                    colors = ButtonDefaults.buttonColors(containerColor = HeaderSosRed),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("અન્ય એપમાં ખોલો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onDownload,
                                    border = BorderStroke(1.dp, HrmsOfficialGreen),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, tint = HrmsOfficialGreen, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("ડાઉનલોડ કરો", fontFamily = GujaratiFontFamily, color = HrmsOfficialGreen, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                else -> {
                    val activeHolder = holder!!
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    if (zoom != 1f) {
                                        val next = (scale * zoom).coerceIn(1f, 4f)
                                        scale = next
                                        if (next <= 1.01f) {
                                            panX = 0f
                                        }
                                    } else if (scale > 1.05f) {
                                        val maxPan = (scale - 1f) * 520f
                                        panX = (panX + pan.x).coerceIn(-maxPan, maxPan)
                                    }
                                }
                            }
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = panX
                                },
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                count = totalPages,
                                key = { idx -> "${pdfFile.absolutePath}_$idx" }
                            ) { idx ->
                                PdfPageLazyItem(
                                    holder = activeHolder,
                                    pageIndex = idx,
                                    totalPages = totalPages,
                                    scale = scale
                                )
                            }
                        }
                    }

                    // Bottom Control Bar: Zoom - / % / + / Reset  |  Prev / X / Y / Next
                    Surface(
                        color = HrmsOfficialGreen,
                        shadowElevation = 6.dp
                    ) {
                        Column {
                            HorizontalDivider(thickness = 1.dp, color = HrmsOfficialGold.copy(alpha = 0.6f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                // Zoom Controls
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            scale = (scale - 0.5f).coerceAtLeast(1f)
                                            if (scale <= 1.01f) panX = 0f
                                        },
                                        enabled = scale > 1.01f,
                                        modifier = Modifier.testTag("pdf_zoom_out_btn")
                                    ) {
                                        Icon(
                                            Icons.Filled.ZoomOut,
                                            contentDescription = "ઝૂમ ઓછું કરો",
                                            tint = if (scale > 1.01f) Color.White else Color.White.copy(alpha = 0.35f)
                                        )
                                    }
                                    Surface(
                                        color = Color.White.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable {
                                                scale = 1f
                                                panX = 0f
                                            }
                                            .padding(horizontal = 2.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 8.dp)
                                        ) {
                                            Text(
                                                text = "${(scale * 100).roundToInt()}%",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = HrmsOfficialGold
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { scale = (scale + 0.5f).coerceAtMost(4f) },
                                        enabled = scale < 3.99f,
                                        modifier = Modifier.testTag("pdf_zoom_in_btn")
                                    ) {
                                        Icon(
                                            Icons.Filled.ZoomIn,
                                            contentDescription = "ઝૂમ વધારો",
                                            tint = if (scale < 3.99f) Color.White else Color.White.copy(alpha = 0.35f)
                                        )
                                    }
                                }

                                // Page Navigation Controls
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            val target = (currentPageIndex - 1).coerceAtLeast(0)
                                            scope.launch { listState.animateScrollToItem(target) }
                                        },
                                        enabled = currentPageIndex > 0,
                                        modifier = Modifier.testTag("pdf_prev_page_btn")
                                    ) {
                                        Icon(
                                            Icons.Filled.ChevronLeft,
                                            contentDescription = "પાછલું પાનું",
                                            tint = if (currentPageIndex > 0) Color.White else Color.White.copy(alpha = 0.35f)
                                        )
                                    }
                                    Text(
                                        text = "${currentPageIndex + 1} / $totalPages",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                    IconButton(
                                        onClick = {
                                            val target = (currentPageIndex + 1).coerceAtMost((totalPages - 1).coerceAtLeast(0))
                                            scope.launch { listState.animateScrollToItem(target) }
                                        },
                                        enabled = currentPageIndex < totalPages - 1,
                                        modifier = Modifier.testTag("pdf_next_page_btn")
                                    ) {
                                        Icon(
                                            Icons.Filled.ChevronRight,
                                            contentDescription = "આગલું પાનું",
                                            tint = if (currentPageIndex < totalPages - 1) Color.White else Color.White.copy(alpha = 0.35f)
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
}
