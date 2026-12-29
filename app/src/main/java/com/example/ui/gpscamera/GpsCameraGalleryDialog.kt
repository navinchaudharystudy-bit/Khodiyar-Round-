package com.example.ui.gpscamera

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import kotlinx.coroutines.launch
import java.io.File

@Composable
internal fun GpsCameraGalleryDialog(
    items: List<GpsEvidenceItem>,
    beatName: String,
    officerName: String,
    decimalPlaces: Int,
    onAttach: (GpsEvidenceItem, GpsAttachTarget) -> Unit,
    onDelete: (GpsEvidenceItem) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var activeItem by remember { mutableStateOf<GpsEvidenceItem?>(null) }
    var isExportingPdf by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFFF6F7F4),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Header
                Surface(color = HeaderDeepGreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "પાછા", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GPS પુરાવા ગેલેરી (${items.size})",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp,
                                color = HeroPillGoldBg
                            )
                            Text(
                                text = if (selectionMode) "PDF માટે ${selectedIds.size}/6 પસંદ કરેલ" else "2, 4 કે 6 ફોટા પસંદ કરીને A4 PDF બનાવો",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        TextButton(
                            onClick = {
                                selectionMode = !selectionMode
                                if (!selectionMode) selectedIds = emptySet()
                            }
                        ) {
                            Text(
                                text = if (selectionMode) "રદ" else "પસંદ કરો",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = HeroPillGoldBg
                            )
                        }
                    }
                }

                // Grid
                if (items.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Filled.PhotoLibrary,
                                contentDescription = null,
                                tint = HeaderDeepGreen.copy(alpha = 0.4f),
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "હજી કોઈ GPS પુરાવો કેપ્ચર નથી થયો",
                                fontFamily = GujaratiFontFamily,
                                color = Color(0xFF475569)
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(items, key = { it.id }) { item ->
                            val isSelected = selectedIds.contains(item.id)
                            val thumbFile = File(item.thumbnailPath.ifBlank { item.filePath })
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black)
                                    .then(
                                        if (isSelected) Modifier.border(3.dp, HeaderRoyalGold, RoundedCornerShape(10.dp))
                                        else Modifier
                                    )
                                    .clickable {
                                        if (selectionMode) {
                                            selectedIds = if (isSelected) {
                                                selectedIds - item.id
                                            } else if (selectedIds.size < 6) {
                                                selectedIds + item.id
                                            } else {
                                                onShowMessage("એક A4 PDF માં મહત્તમ 6 ફોટા પસંદ કરી શકાય છે.")
                                                selectedIds
                                            }
                                        } else {
                                            activeItem = item
                                        }
                                    }
                            ) {
                                if (thumbFile.exists()) {
                                    AsyncImage(
                                        model = thumbFile,
                                        contentDescription = item.proofCode,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Surface(
                                    color = HeaderDeepGreen.copy(alpha = 0.8f),
                                    shape = RoundedCornerShape(topStart = 6.dp),
                                    modifier = Modifier.align(Alignment.BottomEnd)
                                ) {
                                    Text(
                                        text = item.categoryTag.shortBadge,
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 9.sp,
                                        color = HeroPillGoldBg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                                if (item.mediaType == GpsMediaType.VIDEO) {
                                    Icon(
                                        Icons.Filled.Videocam,
                                        contentDescription = "વિડિઓ",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(4.dp)
                                            .size(18.dp)
                                    )
                                }
                                if (selectionMode) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) HeaderRoyalGold else Color.Black.copy(alpha = 0.55f))
                                            .border(1.5.dp, Color.White, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = "પસંદ કરેલ",
                                                tint = HeaderDeepGreen,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom A4 Multi-Photo PDF bar
                if (selectionMode || selectedIds.isNotEmpty()) {
                    Surface(
                        color = Color.White,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "ઝડપી પસંદગી: 2, 4 અથવા 6 ફોટા (${selectedIds.size} પસંદ)",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = Color(0xFF334155)
                            )
                            Button(
                                onClick = {
                                    val chosen = items.filter { it.id in selectedIds }
                                    if (chosen.isEmpty()) return@Button
                                    isExportingPdf = true
                                    scope.launch {
                                        val pdf = GpsCameraPdfExporter.generateEvidencePdf(
                                            context = context,
                                            items = chosen,
                                            beatName = beatName,
                                            officerName = officerName,
                                            decimals = decimalPlaces
                                        )
                                        isExportingPdf = false
                                        if (pdf != null) {
                                            onShowMessage("A4 પુરાવા PDF તૈયાર થઈ ગઈ ✓")
                                            GpsCameraStore.sharePdfFile(context, pdf, "ગુજરાત વન વિભાગ GPS પુરાવા અહેવાલ (${chosen.size} ફોટા)")
                                        } else {
                                            onShowMessage("PDF બનાવવામાં ભૂલ આવી.")
                                        }
                                    }
                                },
                                enabled = selectedIds.isNotEmpty() && !isExportingPdf,
                                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("gps_gallery_export_pdf_btn")
                            ) {
                                if (isExportingPdf) {
                                    CircularProgressIndicator(
                                        color = HeroPillGoldBg,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = HeroPillGoldBg)
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "A4 પુરાવા PDF બનાવો અને શેર કરો",
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    activeItem?.let { item ->
        var confirmDelete by remember { mutableStateOf(false) }
        var showAttachMenu by remember { mutableStateOf(false) }

        Dialog(
            onDismissRequest = { activeItem = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = HeaderDeepGreen,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, HeaderRoyalGold),
                modifier = Modifier.fillMaxWidth(0.94f)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.categoryTag.labelGu,
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = HeroPillGoldBg
                            )
                            Text(
                                text = "${item.proofCode} • ${item.dateTimeDisplay}",
                                style = TextStyle(
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                        IconButton(onClick = { activeItem = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 380.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        val preview = if (item.mediaType == GpsMediaType.VIDEO) item.thumbnailPath else item.filePath
                        if (preview.isNotBlank() && File(preview).exists()) {
                            AsyncImage(
                                model = File(preview),
                                contentDescription = item.proofCode,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Text(
                        text = "GPS: ${item.formatLatLng(decimalPlaces)} | ઊંચાઈ: ${item.formatAltitude()} | Heading: ${item.formatHeading()}\nSHA-256: ${item.shortSha256}${if (item.attachedTo.isNotBlank()) " • જોડેલ: ${item.attachedTo}" else ""}",
                        style = TextStyle(
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFFD1FAE5),
                            fontFeatureSettings = "tnum"
                        )
                    )

                    if (showAttachMenu) {
                        GpsAttachTarget.entries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { target ->
                                    Button(
                                        onClick = {
                                            onAttach(item, target)
                                            showAttachMenu = false
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.White,
                                            contentColor = HeaderDeepGreen
                                        ),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Text(target.labelGu, fontFamily = GujaratiFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { showAttachMenu = !showAttachMenu },
                            colors = ButtonDefaults.buttonColors(containerColor = HeroPillGoldBg, contentColor = HeaderDeepGreen),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("જોડો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { GpsCameraStore.shareToWhatsAppOrChooser(context, item, decimalPlaces, preferWhatsApp = true) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A), contentColor = Color.White),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("શેર", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "કાઢી નાખો", tint = Color(0xFFFCA5A5))
                        }
                    }

                    if (confirmDelete) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("કાઢી નાખવું છે?", fontFamily = GujaratiFontFamily, color = Color.White, fontSize = 12.sp)
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = { confirmDelete = false }) {
                                Text("ના", fontFamily = GujaratiFontFamily, color = Color.White)
                            }
                            TextButton(onClick = {
                                onDelete(item)
                                confirmDelete = false
                                activeItem = null
                            }) {
                                Text("હા, કાઢો", fontFamily = GujaratiFontFamily, color = Color(0xFFFCA5A5), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
