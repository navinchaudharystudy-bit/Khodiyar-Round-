package com.example.ui.gpscamera

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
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
import java.io.File
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun RuleOfThirdsGridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val color = Color.White.copy(alpha = 0.42f)
        val stroke = 1.dp.toPx()
        val w = size.width
        val h = size.height
        drawLine(color, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = stroke)
        drawLine(color, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), strokeWidth = stroke)
        drawLine(color, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = stroke)
        drawLine(color, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), strokeWidth = stroke)
    }
}

@Composable
internal fun AutoLevelBubbleOverlay(
    orientation: GpsOrientationState,
    modifier: Modifier = Modifier
) {
    val isLevel = orientation.isLevel
    val activeColor = if (isLevel) Color(0xFF4ADE80) else HeroPillGoldBg
    val displayRoll = (-orientation.rollDeg).coerceIn(-35f, 35f)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(180.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = size.minDimension * 0.24f

            // Fixed reference ticks
            drawLine(
                color = Color.White.copy(alpha = 0.7f),
                start = Offset(cx - radius - 26.dp.toPx(), cy),
                end = Offset(cx - radius - 8.dp.toPx(), cy),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White.copy(alpha = 0.7f),
                start = Offset(cx + radius + 8.dp.toPx(), cy),
                end = Offset(cx + radius + 26.dp.toPx(), cy),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Center circle ring
            drawCircle(
                color = activeColor.copy(alpha = 0.55f),
                radius = radius,
                center = Offset(cx, cy),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Rotating horizon line
            rotate(degrees = displayRoll, pivot = Offset(cx, cy)) {
                drawLine(
                    color = activeColor,
                    start = Offset(cx - radius - 14.dp.toPx(), cy),
                    end = Offset(cx + radius + 14.dp.toPx(), cy),
                    strokeWidth = if (isLevel) 2.5.dp.toPx() else 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Moving bubble dot
            val bubbleOffsetX = (orientation.rollDeg / 20f).coerceIn(-1f, 1f) * (radius * 0.58f)
            drawCircle(
                color = activeColor,
                radius = 4.5.dp.toPx(),
                center = Offset(cx + bubbleOffsetX, cy)
            )
        }

        Surface(
            color = Color.Black.copy(alpha = 0.58f),
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, activeColor.copy(alpha = 0.75f)),
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = 58.dp)
        ) {
            Text(
                text = String.format(Locale.US, "%s %.1f°", if (isLevel) "લેવલ" else "ઝુકાવ", abs(orientation.rollDeg)),
                style = TextStyle(
                    fontFamily = GujaratiFontFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = activeColor,
                    fontFeatureSettings = "tnum"
                ),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
internal fun GpsCameraSettingsDialog(
    initialSettings: GpsCameraSettings,
    defaultBeatName: String,
    onSave: (GpsCameraSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(initialSettings) { mutableStateOf(initialSettings) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "વોટરમાર્ક અને કેમેરા સેટિંગ્સ",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = HeaderDeepGreen
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = HeaderDeepGreen)
                    }
                }

                HorizontalDivider(color = HeaderRoyalGold.copy(alpha = 0.35f))

                OutlinedTextField(
                    value = draft.officerName,
                    onValueChange = { draft = draft.copy(officerName = it) },
                    label = { Text("અધિકારીનું નામ (Footer)", fontFamily = GujaratiFontFamily) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = draft.beatNameOverride,
                    onValueChange = { draft = draft.copy(beatNameOverride = it) },
                    label = { Text("વિસ્તારનું નામ", fontFamily = GujaratiFontFamily) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "GPS દશાંશ ચોકસાઈ",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = HeaderDeepGreen
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(5, 6, 7, 8).forEach { dec ->
                        FilterChip(
                            selected = draft.decimalPlaces == dec,
                            onClick = { draft = draft.copy(decimalPlaces = dec) },
                            label = {
                                Text(
                                    "$dec",
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gps_decimal_chip_$dec")
                        )
                    }
                }

                Text(
                    text = "વોટરમાર્કમાં શું રાખવું (ON/OFF પસંદગી)",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = HeaderDeepGreen
                )

                SettingToggleRow("GPS કોઓર્ડિનેટ્સ", draft.showGps) { draft = draft.copy(showGps = it) }
                SettingToggleRow("ઊંચાઈ (Altitude)", draft.showAltitude) { draft = draft.copy(showAltitude = it) }
                SettingToggleRow("Heading / દિશા", draft.showHeading) { draft = draft.copy(showHeading = it) }
                SettingToggleRow("તારીખ અને સમય", draft.showDateTime) { draft = draft.copy(showDateTime = it) }
                SettingToggleRow("ID અને SHA-256", draft.showProofCode) { draft = draft.copy(showProofCode = it) }
                SettingToggleRow("Clicked via... લાઈન", draft.showClickedVia) { draft = draft.copy(showClickedVia = it) }
                SettingToggleRow("નોંધ (Custom Note)", draft.showCustomNote) { draft = draft.copy(showCustomNote = it) }
                HorizontalDivider(color = Color(0xFFE2E8F0))
                SettingToggleRow("સાયલન્ટ શટર (વન્યજીવ માટે)", draft.silentShutter) { draft = draft.copy(silentShutter = it) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("રદ કરો", fontFamily = GujaratiFontFamily)
                    }
                    Button(
                        onClick = {
                            onSave(draft)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gps_camera_settings_save_btn")
                    ) {
                        Text("સાચવો", fontFamily = GujaratiFontFamily, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontFamily = GujaratiFontFamily,
            fontSize = 13.sp,
            color = Color(0xFF1E293B),
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = HeaderDeepGreen
            )
        )
    }
}

@Composable
internal fun GpsCameraQuickNoteDialog(
    initialNote: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var note by remember(initialNote) { mutableStateOf(initialNote) }
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val matches = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull().orEmpty().trim()
            if (spoken.isNotBlank()) {
                note = if (note.isBlank()) spoken else "$note $spoken"
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.65f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "ફોટા પર ૧-લાઇન નોંધ ઉમેરો",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = HeaderDeepGreen
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 120) note = it },
                    label = { Text("નોંધ લખો અથવા માઈક દબાવો", fontFamily = GujaratiFontFamily) },
                    placeholder = { Text("દા.ત. સાગના લાકડા જપ્ત, પેટ્રોલિંગ નોંધ", fontFamily = GujaratiFontFamily, fontSize = 12.sp) },
                    maxLines = 2,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "gu-IN")
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "ગુજરાતીમાં નોંધ બોલો...")
                                }
                                runCatching { voiceLauncher.launch(intent) }
                            }
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = "અવાજથી નોંધ", tint = HeaderDeepGreen)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "${note.length}/120 અક્ષર • આ નોંધ ફોટાના વોટરમાર્કમાં છપાશે",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 11.sp,
                    color = Color(0xFF475569)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = {
                            onSave("")
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("સાફ કરો", fontFamily = GujaratiFontFamily)
                    }
                    Button(
                        onClick = {
                            onSave(note.trim())
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("લાગુ કરો", fontFamily = GujaratiFontFamily, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
internal fun GpsPostCaptureDialog(
    item: GpsEvidenceItem,
    decimalPlaces: Int,
    onAttach: (GpsEvidenceItem, GpsAttachTarget) -> Unit,
    onShareWhatsApp: (GpsEvidenceItem) -> Unit,
    onExportGallery: (GpsEvidenceItem) -> Unit,
    onKeepOfflineAndClose: () -> Unit
) {
    var showAttachPicker by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onKeepOfflineAndClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = HeaderDeepGreen,
            border = BorderStroke(1.5.dp, HeaderRoyalGold.copy(alpha = 0.8f)),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
                .wrapContentHeight()
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (item.mediaType == GpsMediaType.VIDEO) "વિડિઓ પુરાવો તૈયાર ✓" else "GPS ફોટો પુરાવો તૈયાર ✓",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = HeroPillGoldBg
                        )
                        Text(
                            text = "ID: ${item.proofCode} • SHA: ${item.shortSha256}",
                            style = TextStyle(
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.82f),
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onKeepOfflineAndClose) {
                        Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                    }
                }

                // Image or Video Thumbnail preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp, max = 360.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    val previewPath = if (item.mediaType == GpsMediaType.VIDEO) item.thumbnailPath else item.filePath
                    if (previewPath.isNotBlank() && File(previewPath).exists()) {
                        AsyncImage(
                            model = File(previewPath),
                            contentDescription = "કેપ્ચર થયેલ પુરાવો",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (item.mediaType == GpsMediaType.VIDEO) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.6f),
                            shape = CircleShape
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "વિડિઓ",
                                tint = Color.White,
                                modifier = Modifier.padding(10.dp).size(36.dp)
                            )
                        }
                    }
                }

                // Metadata readout card
                Surface(
                    color = Color.Black.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "GPS: ${item.formatLatLng(decimalPlaces)} • ${item.categoryTag.labelGu}",
                            style = TextStyle(
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                fontFeatureSettings = "tnum"
                            )
                        )
                        Text(
                            text = "ઊંચાઈ: ${item.formatAltitude()} | Heading: ${item.formatHeading()} | ${item.dateTimeDisplay}",
                            style = TextStyle(
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                color = Color(0xFFD1FAE5),
                                fontFeatureSettings = "tnum"
                            )
                        )
                        if (item.note.isNotBlank()) {
                            Text(
                                text = "નોંધ: ${item.note}",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                color = Color(0xFFFEF08A)
                            )
                        }
                    }
                }

                if (showAttachPicker) {
                    Text(
                        text = "કયા રજીસ્ટરમાં જોડવું છે?",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HeroPillGoldBg
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GpsAttachTarget.entries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { target ->
                                    Button(
                                        onClick = {
                                            onAttach(item, target)
                                            showAttachPicker = false
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.White,
                                            contentColor = HeaderDeepGreen
                                        ),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Text(
                                            text = target.labelGu,
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Required primary post-capture actions
                Button(
                    onClick = { showAttachPicker = !showAttachPicker },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HeroPillGoldBg,
                        contentColor = HeaderDeepGreen
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("gps_post_attach_btn")
                ) {
                    Icon(Icons.Filled.AttachFile, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "ડાયરી / POR / PBR માં જોડો",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onShareWhatsApp(item) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF16A34A),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("gps_post_whatsapp_btn")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("WhatsApp શેર", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            onExportGallery(item)
                            onKeepOfflineAndClose()
                        },
                        border = BorderStroke(1.dp, HeroPillGoldBg.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("gps_post_offline_save_btn")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ઓફલાઈન સેવ", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
