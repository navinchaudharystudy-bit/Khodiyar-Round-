package com.example.ui.measure

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.CountedDotItem
import com.example.data.remote.GeminiMeasureCounter
import com.example.data.remote.GeminiWildlifeAnalyzer
import com.example.ui.components.EmptyFieldState
import com.example.ui.components.LegalReportPreviewDialog
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import com.example.util.LegalReportFormatter
import com.example.util.LocationHelper
import com.example.util.ReportAndExportEngine
import com.example.util.SmartMeasureEngine
import com.example.util.SmartMeasureHistoryStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val IvoryCanvas = Color(0xFFF7F4E8)
private val SecondaryCream = Color(0xFFF5F1E1)
private val GoldBorderSoft = HeaderRoyalGold.copy(alpha = 0.4f)
private val PrimaryGoldBorder = HeaderRoyalGold.copy(alpha = 0.6f)

private enum class MeasureTab(val label: String, val icon: ImageVector) {
    LIVE_CAMERA("લાઈવ કેમેરા", Icons.Filled.Videocam),
    PHOTO_CALIB("ફોટો માપન", Icons.Filled.Straighten),
    AI_COUNT("AI ગણતરી", Icons.Filled.FormatListNumbered),
    CLINOMETER("વૃક્ષ ઊંચાઈ", Icons.Filled.Park),
    TIMBER("લાકડા ઘનફળ", Icons.Filled.Forest),
    LAND_AREA("જમીન ક્ષેત્રફળ", Icons.Filled.CropSquare),
    VOLUME("કુંડ / ચેકડેમ", Icons.Filled.WaterDrop),
    TABLE_PDF("ટેબલ / PDF", Icons.Filled.TableChart)
}

private val QuickCountChips = listOf("રોપા", "લાકડા", "પથ્થર", "પશુ", "થાંભલા")

@Composable
fun SmartMeasureAndCountScreen(
    analyzer: GeminiWildlifeAnalyzer,
    onBack: () -> Unit,
    onSaveToDiary: (noteText: String) -> Unit,
    onShowMessage: (String) -> Unit,
    officerName: String = "",
    beatName: String = "",
    rangeName: String = "",
    roundName: String = "",
    onSendToRegister: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tilt = rememberPhoneTiltState()
    var activeTab by remember { mutableStateOf(MeasureTab.LIVE_CAMERA) }
    var showHistory by remember { mutableStateOf(false) }
    var currentResult by remember { mutableStateOf<SmartMeasureEngine.MeasureResult?>(null) }
    var showAuditDialog by remember { mutableStateOf(false) }
    var showSendDialog by remember { mutableStateOf(false) }
    var showPdfShareDialog by remember { mutableStateOf(false) }
    var showLegalPreview by remember { mutableStateOf(false) }
    var isSavingGps by remember { mutableStateOf(false) }
    var historyItems by remember { mutableStateOf(SmartMeasureHistoryStore.loadRecords(context)) }

    BackHandler {
        if (showHistory) showHistory = false else onBack()
    }

    // Photo Calibration state
    var selectedRef by remember { mutableStateOf(SmartMeasureEngine.ReferenceObject.ATM_CARD) }
    var customRefMmText by remember { mutableStateOf("1000") }
    var photoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var perspectiveMode by remember { mutableStateOf(false) }
    var refStart by remember { mutableStateOf(Offset(0.18f, 0.25f)) }
    var refEnd by remember { mutableStateOf(Offset(0.45f, 0.25f)) }
    var targetStart by remember { mutableStateOf(Offset(0.22f, 0.65f)) }
    var targetEnd by remember { mutableStateOf(Offset(0.75f, 0.65f)) }
    var quadPoints by remember {
        mutableStateOf(
            listOf(Offset(0.20f, 0.20f), Offset(0.65f, 0.22f), Offset(0.68f, 0.52f), Offset(0.18f, 0.50f))
        )
    }

    // AI Counting state
    var countBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var countHint by remember { mutableStateOf("") }
    var countedItems by remember { mutableStateOf<List<CountedDotItem>>(emptyList()) }
    var countConfidence by remember { mutableIntStateOf(0) }
    var countWarning by remember { mutableStateOf("") }
    var isCountingAi by remember { mutableStateOf(false) }

    // Timber multi-log register state
    var timberLogs by remember { mutableStateOf<List<SmartMeasureEngine.TimberLogEntry>>(emptyList()) }

    fun officerMetaFooter(): String = buildString {
        val parts = listOf(
            officerName.takeIf { it.isNotBlank() }?.let { "અધિકારી: $it" },
            beatName.takeIf { it.isNotBlank() }?.let { "બીટ: $it" },
            roundName.takeIf { it.isNotBlank() }?.let { "રાઉન્ડ: $it" },
            rangeName.takeIf { it.isNotBlank() }?.let { "રેન્જ: $it" }
        ).filterNotNull()
        if (parts.isNotEmpty()) appendLine(parts.joinToString(" | "))
        append("Generated by Khodiyar Round")
    }

    fun buildExportSummary(res: SmartMeasureEngine.MeasureResult): String =
        "${res.toPlainSummary()}\n${officerMetaFooter()}"

    fun publishResult(res: SmartMeasureEngine.MeasureResult) {
        currentResult = res
        SmartMeasureHistoryStore.saveRecord(context, res)
        historyItems = SmartMeasureHistoryStore.loadRecords(context)
    }

    // Media Pickers
    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    }.getOrNull()
                }
                if (bmp != null) {
                    if (activeTab == MeasureTab.AI_COUNT) {
                        countBitmap = bmp
                        countedItems = emptyList()
                        countWarning = ""
                        countConfidence = 0
                    } else {
                        photoBitmap = bmp
                    }
                } else {
                    onShowMessage("ફોટો લોડ થઈ શક્યો નથી.")
                }
            }
        }
    }

    val capturePreviewLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            if (activeTab == MeasureTab.AI_COUNT) {
                countBitmap = bmp
                countedItems = emptyList()
                countWarning = ""
                countConfidence = 0
            } else {
                photoBitmap = bmp
            }
        }
    }

    // PDF / CSV Exports
    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val res = currentResult ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    val enriched = res.copy(
                        secondaryLines = res.secondaryLines + buildList {
                            if (officerName.isNotBlank()) add("અધિકારી" to officerName)
                            if (beatName.isNotBlank()) add("બીટ" to beatName)
                            if (roundName.isNotBlank()) add("રાઉન્ડ" to roundName)
                            if (rangeName.isNotBlank()) add("રેન્જ" to rangeName)
                        }
                    )
                    LegalReportFormatter.writeA4LegalPdf(
                        context = context,
                        outputStream = out,
                        doc = LegalReportFormatter.buildSmartMeasureReport(result = enriched)
                    )
                }
                onShowMessage("A4 PDF અહેવાલ સેવ થયો (Generated by Khodiyar Round).")
            }.onFailure { onShowMessage("PDF સેવમાં ભૂલ આવી.") }
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val res = currentResult ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    val rows = listOf(listOf("મુખ્ય પરિણામ", res.primaryValue, res.primaryUnit)) +
                        res.secondaryLines.map { listOf(it.first, it.second, "") } +
                        listOf(listOf("સ્ત્રોત", "Generated by Khodiyar Round", ""))
                    ReportAndExportEngine.writeCsvReport(
                        outputStream = out,
                        headers = listOf("Parameter", "Value", "Unit"),
                        rows = rows
                    )
                }
                onShowMessage("CSV ફાઈલ સેવ થઈ.")
            }.onFailure { onShowMessage("CSV સેવમાં ભૂલ આવી.") }
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IvoryCanvas)
    ) {
        // Curved Official Gujarat Forest Department Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                .background(HeaderDeepGreen)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { if (showHistory) showHistory = false else onBack() },
                        modifier = Modifier.testTag("measure_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "પાછા જાઓ",
                            tint = Color.White
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = if (showHistory) "માપન હિસ્ટ્રી" else "AI માપન અને ગણતરી",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "🌿 સત્તાવાર ફિલ્ડ માપન સાધનો 🌿",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HeroPillGoldBg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // Circular History Button (top-right)
                    Surface(
                        onClick = { showHistory = !showHistory },
                        shape = CircleShape,
                        color = if (showHistory) HeroPillGoldBg else HeaderDeepGreen,
                        border = BorderStroke(1.5.dp, HeaderRoyalGold),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("measure_history_toggle_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = "હિસ્ટ્રી જુઓ",
                                tint = if (showHistory) HeaderDeepGreen else HeroPillGoldBg,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                // Royal Gold 3.dp bottom border accent
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(HeaderRoyalGold)
                )
            }
        }

        // 4×2 Pill Tab Grid (Hidden when viewing History)
        if (!showHistory) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = MeasureTab.entries
                for (rowIdx in 0..1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (colIdx in 0..3) {
                            val tab = tabs[rowIdx * 4 + colIdx]
                            val selected = activeTab == tab
                            Surface(
                                onClick = { activeTab = tab },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) HeaderDeepGreen else Color.White,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) HeaderRoyalGold else GoldBorderSoft
                                ),
                                shadowElevation = if (selected) 3.dp else 1.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp)
                                    .testTag("measure_tab_${tab.name.lowercase()}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                        tint = if (selected) HeroPillGoldBg else HeaderDeepGreen,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = tab.label,
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (selected) Color.White else HeaderDeepGreen,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .padding(bottom = maxOf(navBottom + 24.dp, 56.dp)),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showHistory) {
                if (historyItems.isEmpty()) {
                    EmptyFieldState(
                        icon = Icons.Filled.History,
                        title = "કોઈ જૂની ગણતરી નથી",
                        subtitle = "તમારી બધી ઓફલાઈન ગણતરીઓ તારીખ-સમય અને Audit Proof સાથે અહીં સેવ રહેશે."
                    )
                } else {
                    historyItems.forEach { h ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, GoldBorderSoft),
                            shadowElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(h.title, fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = HeaderDeepGreen, fontSize = 13.5.sp)
                                    Text(h.primaryDisplay, fontFamily = HeaderEnglishSansFamily, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A), fontSize = 16.sp)
                                    Text("${h.timestampText} • ${h.accuracyBadge}", fontFamily = GujaratiFontFamily, fontSize = 11.sp, color = Color(0xFF64748B))
                                }
                                IconButton(onClick = {
                                    ReportAndExportEngine.copyToClipboard(context, h.title, h.auditProofText)
                                    onShowMessage("કોપી થઈ ગયું.")
                                }) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "કોપી", tint = HeaderDeepGreen)
                                }
                                IconButton(onClick = {
                                    SmartMeasureHistoryStore.deleteRecord(context, h.id)
                                    historyItems = SmartMeasureHistoryStore.loadRecords(context)
                                }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "કાઢો", tint = Color(0xFFB91C1C))
                                }
                            }
                        }
                    }
                }
            } else when (activeTab) {
                MeasureTab.LIVE_CAMERA -> LiveCameraMeasureCountTab(
                    tilt = tilt,
                    analyzer = analyzer,
                    officerName = officerName,
                    beatName = beatName,
                    rangeName = rangeName,
                    roundName = roundName,
                    onResult = ::publishResult,
                    onMessage = onShowMessage
                )

                MeasureTab.PHOTO_CALIB -> {
                    LiveTiltLevelStrip(tilt = tilt)

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, GoldBorderSoft),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "1. રેફરન્સ વસ્તુ પસંદ કરો (ફરજિયાત)",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = HeaderDeepGreen
                            )

                            // 2×3 Grid for Reference Objects (5 official + 6th balanced custom/info card)
                            val refCards = listOf(
                                Triple(SmartMeasureEngine.ReferenceObject.ATM_CARD, "ATM/ID કાર્ડ", "85.6 × 54 mm"),
                                Triple(SmartMeasureEngine.ReferenceObject.A4_PAPER, "A4 કાગળ", "210 × 297 mm"),
                                Triple(SmartMeasureEngine.ReferenceObject.RULER_15CM, "15 cm પટ્ટી", "150 mm"),
                                Triple(SmartMeasureEngine.ReferenceObject.RULER_30CM, "30 cm પટ્ટી", "300 mm"),
                                Triple(SmartMeasureEngine.ReferenceObject.CUSTOM_METER, "1 m લાકડી", "1000 mm / મેન્યુઅલ")
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (row in 0..2) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        for (col in 0..1) {
                                            val idx = row * 2 + col
                                            if (idx < refCards.size) {
                                                val (ref, shortTitle, subSpec) = refCards[idx]
                                                val sel = selectedRef == ref
                                                Surface(
                                                    onClick = { selectedRef = ref },
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = if (sel) HeaderDeepGreen else SecondaryCream,
                                                    border = BorderStroke(
                                                        width = if (sel) 1.5.dp else 1.dp,
                                                        color = if (sel) HeaderRoyalGold else GoldBorderSoft
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 54.dp)
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                        verticalArrangement = Arrangement.Center
                                                    ) {
                                                        Text(
                                                            text = shortTitle,
                                                            fontFamily = GujaratiFontFamily,
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (sel) HeroPillGoldBg else HeaderDeepGreen,
                                                            maxLines = 1
                                                        )
                                                        Text(
                                                            text = subSpec,
                                                            fontFamily = HeaderEnglishSansFamily,
                                                            fontSize = 10.5.sp,
                                                            color = if (sel) Color.White.copy(alpha = 0.85f) else Color(0xFF475569),
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            } else {
                                                // Balanced 6th cell: Quick toggle for 4-point flat mode
                                                Surface(
                                                    onClick = { perspectiveMode = !perspectiveMode },
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = if (perspectiveMode) HeaderDeepGreen else Color.White,
                                                    border = BorderStroke(1.dp, HeaderRoyalGold),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 54.dp)
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                        verticalArrangement = Arrangement.Center
                                                    ) {
                                                        Text(
                                                            text = if (perspectiveMode) "4-પોઈન્ટ ✓" else "4-પોઈન્ટ ફ્લેટ",
                                                            fontFamily = GujaratiFontFamily,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (perspectiveMode) HeroPillGoldBg else HeaderDeepGreen,
                                                            maxLines = 1
                                                        )
                                                        Text(
                                                            text = "ત્રાસો ફોટો સુધારો",
                                                            fontFamily = GujaratiFontFamily,
                                                            fontSize = 10.sp,
                                                            color = if (perspectiveMode) Color.White.copy(alpha = 0.85f) else Color(0xFF475569),
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (selectedRef.isCustom) {
                                OutlinedTextField(
                                    value = customRefMmText,
                                    onValueChange = { customRefMmText = it },
                                    label = { Text("રેફરન્સ લંબાઈ (mm માં, દા.ત. 1000 = 1m)", fontFamily = GujaratiFontFamily) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { capturePreviewLauncher.launch(null) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (tilt.isPerfectLevel) Color(0xFF15803D) else HeaderDeepGreen
                                    ),
                                    border = BorderStroke(1.dp, PrimaryGoldBorder),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (tilt.isPerfectLevel) "કેપ્ચર ✓" else "કેમેરા ફોટો",
                                        fontFamily = GujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    border = BorderStroke(1.dp, HeaderRoyalGold),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = SecondaryCream),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("ગેલેરી", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    val bmp = photoBitmap
                    if (bmp != null) {
                        Text(
                            text = "પોઈન્ટ ખસેડો (આંગળી ઉપર 3× ઝૂમ દેખાશે)",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.5.sp,
                            color = Color(0xFF475569)
                        )
                        CalibratedPhotoMeasureCanvas(
                            bitmap = bmp,
                            perspectiveMode = perspectiveMode,
                            refStart = refStart,
                            refEnd = refEnd,
                            targetStart = targetStart,
                            targetEnd = targetEnd,
                            quadPoints = quadPoints,
                            onUpdateRefStart = { refStart = it },
                            onUpdateRefEnd = { refEnd = it },
                            onUpdateTargetStart = { targetStart = it },
                            onUpdateTargetEnd = { targetEnd = it },
                            onUpdateQuadPoint = { idx, pt ->
                                quadPoints = quadPoints.toMutableList().also { it[idx] = pt }
                            }
                        )
                        Button(
                            onClick = {
                                val w = bmp.width.toDouble()
                                val h = bmp.height.toDouble()
                                val customMm = customRefMmText.trim().toDoubleOrNull() ?: 1000.0
                                val res = SmartMeasureEngine.calculateCalibratedPhotoMeasurement(
                                    refObject = selectedRef,
                                    customRefMm = customMm,
                                    refStart = SmartMeasureEngine.Point2D(refStart.x * w, refStart.y * h),
                                    refEnd = SmartMeasureEngine.Point2D(refEnd.x * w, refEnd.y * h),
                                    targetStart = SmartMeasureEngine.Point2D(targetStart.x * w, targetStart.y * h),
                                    targetEnd = SmartMeasureEngine.Point2D(targetEnd.x * w, targetEnd.y * h),
                                    perspectiveQuad = if (perspectiveMode) quadPoints.map { SmartMeasureEngine.Point2D(it.x * w, it.y * h) } else null
                                )
                                if (res == null) onShowMessage("રેફરન્સ અને લક્ષ્ય બિંદુઓ યોગ્ય રીતે ગોઠવો.")
                                else publishResult(res)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                            border = BorderStroke(1.dp, PrimaryGoldBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Straighten, contentDescription = null, tint = HeroPillGoldBg)
                            Spacer(Modifier.width(8.dp))
                            Text("કેલિબ્રેટેડ માપ ગણો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        EmptyFieldState(
                            icon = Icons.Filled.CameraAlt,
                            title = "ઝીરો-ગેસવર્ક ઓપ્ટિકલ માપન",
                            subtitle = "રેફરન્સ વસ્તુ સાથે ફોટો પાડો અથવા ગેલેરીમાંથી પસંદ કરો — કોઈ અંદાજિત માપ બતાવવામાં આવતું નથી."
                        )
                    }
                }

                MeasureTab.AI_COUNT -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, GoldBorderSoft),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "AI સંખ્યા ગણતરી (1, 2, 3... ડોટ ઓવરલે)",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = HeaderDeepGreen
                            )
                            // Quick-select chips: રોપા | લાકડા | પથ્થર | પશુ | થાંભલા
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                QuickCountChips.forEach { chip ->
                                    val sel = countHint.equals(chip, ignoreCase = true)
                                    FilterChip(
                                        selected = sel,
                                        onClick = { countHint = chip },
                                        label = {
                                            Text(
                                                text = chip,
                                                fontFamily = GujaratiFontFamily,
                                                fontSize = 12.sp,
                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = HeaderDeepGreen,
                                            selectedLabelColor = HeroPillGoldBg
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = countHint,
                                onValueChange = { countHint = it },
                                label = { Text("શું ગણવું છે? (દા.ત. રોપા, લાકડા, પથ્થર, પશુ)", fontFamily = GujaratiFontFamily) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { capturePreviewLauncher.launch(null) },
                                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                                    border = BorderStroke(1.dp, PrimaryGoldBorder),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("ફોટો પાડો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    border = BorderStroke(1.dp, HeaderRoyalGold),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = SecondaryCream),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("ગેલેરી", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen, fontWeight = FontWeight.Bold)
                                }
                            }
                            val cbmp = countBitmap
                            if (cbmp != null) {
                                Button(
                                    onClick = {
                                        isCountingAi = true
                                        scope.launch {
                                            val aiRes = GeminiMeasureCounter.countObjectsInBitmap(analyzer, cbmp, countHint.trim())
                                            isCountingAi = false
                                            aiRes.onSuccess { data ->
                                                countedItems = data.items
                                                countConfidence = data.confidencePercent
                                                countWarning = data.warnings
                                                publishResult(
                                                    SmartMeasureEngine.MeasureResult(
                                                        title = "AI સંખ્યા ગણતરી (${countHint.ifBlank { "વસ્તુઓ" }})",
                                                        primaryValue = "${data.items.size}",
                                                        primaryUnit = "નંગ",
                                                        secondaryLines = buildList {
                                                            add("AI વિશ્વસનીયતા" to "${data.confidencePercent}%")
                                                            if (data.warnings.isNotBlank()) add("ચેતવણી" to data.warnings)
                                                        },
                                                        accuracyBadge = "AI વિશ્વસનીયતા: ${data.confidencePercent}%",
                                                        isExactMath = false,
                                                        auditSteps = listOf(
                                                            "કુલ ઓળખાયેલી વસ્તુઓ: ${data.items.size}",
                                                            "ખાલી જગ્યાએ ટેપ = +1, જૂના ડોટ પર ટેપ = -1 કરીને મેન્યુઅલી ચકાસી શકો છો."
                                                        ),
                                                        modeTag = "AI_COUNT"
                                                    )
                                                )
                                            }.onFailure { err ->
                                                onShowMessage(err.localizedMessage ?: "AI ગણતરીમાં ભૂલ આવી.")
                                            }
                                        }
                                    },
                                    enabled = !isCountingAi,
                                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                                    border = BorderStroke(1.dp, PrimaryGoldBorder),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    if (isCountingAi) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = HeroPillGoldBg, strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = HeroPillGoldBg)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text("Gemini AI થી ગણો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                                }

                                Text(
                                    text = "વન-ટેપ કરેક્શન: ખાલી જગ્યાએ ટેપ = +1  |  જૂના ડોટ પર ટેપ = -1  (કુલ: ${countedItems.size})",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 11.5.sp,
                                    color = HeaderDeepGreen,
                                    fontWeight = FontWeight.SemiBold
                                )
                                AiCountDotOverlayCanvas(
                                    bitmap = cbmp,
                                    items = countedItems,
                                    onAddDot = { nx, ny ->
                                        val next = countedItems + CountedDotItem(countedItems.size + 1, nx, ny, countHint.ifBlank { "મેન્યુઅલ" })
                                        countedItems = next
                                        publishResult(
                                            SmartMeasureEngine.MeasureResult(
                                                title = "સંખ્યા ગણતરી (મેન્યુઅલ અપડેટેડ)",
                                                primaryValue = "${next.size}",
                                                primaryUnit = "નંગ",
                                                secondaryLines = listOf("AI વિશ્વસનીયતા" to if (countConfidence > 0) "$countConfidence%" else "મેન્યુઅલ"),
                                                accuracyBadge = if (countConfidence > 0) "AI વિશ્વસનીયતા: $countConfidence%" else "મેન્યુઅલ વેરિફાઈડ",
                                                isExactMath = false,
                                                auditSteps = listOf("કુલ ચકાસાયેલા ડોટ્સ: ${next.size}", countWarning.ifBlank { "કોઈ ચેતવણી નથી" }),
                                                modeTag = "AI_COUNT"
                                            )
                                        )
                                    },
                                    onRemoveDot = { idx ->
                                        val next = countedItems.toMutableList().also { it.removeAt(idx) }
                                        countedItems = next
                                        currentResult = currentResult?.copy(primaryValue = "${next.size}")
                                    }
                                )
                            }
                        }
                    }
                }

                MeasureTab.CLINOMETER -> DualAngleClinometerSection(
                    tilt = tilt,
                    onResult = ::publishResult,
                    onMessage = onShowMessage
                )

                MeasureTab.TIMBER -> TimberVolumeSection(
                    logs = timberLogs,
                    onAddLog = { timberLogs = timberLogs + it },
                    onDeleteLog = { id ->
                        val next = timberLogs.filterNot { it.id == id }
                        timberLogs = next
                        SmartMeasureEngine.summarizeTimberRegister(next)?.let { currentResult = it }
                    },
                    onClearLogs = {
                        timberLogs = emptyList()
                        currentResult = null
                    },
                    onResult = ::publishResult,
                    onMessage = onShowMessage
                )

                MeasureTab.LAND_AREA -> LandAreaHeronSection(
                    onResult = ::publishResult,
                    onMessage = onShowMessage
                )

                MeasureTab.VOLUME -> WaterCheckdamVolumeSection(
                    onResult = ::publishResult,
                    onMessage = onShowMessage
                )

                MeasureTab.TABLE_PDF -> TablePdfExtractorSection(
                    onResult = ::publishResult,
                    onMessage = onShowMessage
                )
            }

            // Official Government Record-Ready Result Card (#0B3624 + #D4AF37 border)
            val res = currentResult
            if (res != null && !showHistory) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = HeaderDeepGreen,
                    border = BorderStroke(1.5.dp, HeaderRoyalGold.copy(alpha = 0.85f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth().testTag("measure_result_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (res.isExactMath) Color(0xFF15803D) else HeroPillGoldBg
                            ) {
                                Text(
                                    text = res.accuracyBadge,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (res.isExactMath) Color.White else HeaderDeepGreen,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            TextButton(
                                onClick = { showAuditDialog = true },
                                modifier = Modifier.testTag("measure_audit_proof_btn")
                            ) {
                                Icon(Icons.Filled.Verified, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ગણતરી જુઓ", fontFamily = GujaratiFontFamily, color = HeroPillGoldBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        Text(
                            text = res.title,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = res.primaryValue,
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = HeroPillGoldBg
                            )
                            Text(
                                text = res.primaryUnit,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }

                        res.secondaryLines.forEach { (k, v) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(k, fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.78f))
                                Text(v, fontFamily = HeaderEnglishSansFamily, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }

                        HorizontalDivider(color = HeaderRoyalGold.copy(alpha = 0.4f))

                        // 3 Compact Primary Field Actions: GPS સાથે સેવ | રજિસ્ટરમાં મોકલો | PDF / શેર
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (isSavingGps) return@Button
                                    isSavingGps = true
                                    scope.launch {
                                        val gps = runCatching {
                                            if (LocationHelper.hasLocationPermission(context)) {
                                                LocationHelper.getCurrentLocation(context)
                                            } else null
                                        }.getOrNull()
                                        val now = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(Date())
                                        val gpsLabel = gps?.formatText() ?: "GPS ઉપલબ્ધ નથી"
                                        val enriched = res.copy(
                                            secondaryLines = res.secondaryLines
                                                .filterNot { it.first == "GPS" || it.first == "સમય" } +
                                                listOf("GPS" to gpsLabel, "સમય" to now)
                                        )
                                        publishResult(enriched)
                                        isSavingGps = false
                                        onShowMessage("GPS સાથે સેવ થયું: $gpsLabel")
                                    }
                                },
                                enabled = !isSavingGps,
                                colors = ButtonDefaults.buttonColors(containerColor = HeroPillGoldBg, contentColor = HeaderDeepGreen),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("measure_save_gps_btn")
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (isSavingGps) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = HeaderDeepGreen, strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Text("GPS સાથે સેવ", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 1)
                                }
                            }
                            Button(
                                onClick = { showSendDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D), contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("measure_send_register_btn")
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("રજિસ્ટરમાં મોકલો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 1)
                                }
                            }
                            Button(
                                onClick = { showPdfShareDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = SecondaryCream, contentColor = HeaderDeepGreen),
                                border = BorderStroke(1.dp, HeaderRoyalGold),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("measure_pdf_share_btn")
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("PDF / શેર", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 1)
                                }
                            }
                        }

                        // Secondary utility row (CSV / Copy / A4 Legal Report)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { csvLauncher.launch("KhodiyarRound_Measure_${System.currentTimeMillis()}.csv") },
                                border = BorderStroke(1.dp, HeroPillGoldBg),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("CSV", fontFamily = HeaderEnglishSansFamily, color = HeroPillGoldBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    ReportAndExportEngine.copyToClipboard(context, res.title, buildExportSummary(res))
                                    onShowMessage("પરિણામ કોપી થઈ ગયું.")
                                },
                                border = BorderStroke(1.dp, HeroPillGoldBg),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Copy", fontFamily = HeaderEnglishSansFamily, color = HeroPillGoldBg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { showLegalPreview = true },
                                border = BorderStroke(1.dp, HeroPillGoldBg),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1.4f).heightIn(min = 48.dp).testTag("measure_legal_report_btn")
                            ) {
                                Icon(Icons.Filled.Gavel, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("A4 કાયદાકીય", fontFamily = GujaratiFontFamily, color = HeroPillGoldBg, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    // Audit Proof Dialog
    if (showAuditDialog && currentResult != null) {
        val res = currentResult!!
        AlertDialog(
            onDismissRequest = { showAuditDialog = false },
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = "ગણતરી પુરાવો (Audit Proof)",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "POR / પંચનામા રેકોર્ડ માટે સ્ટેપ-બાય-સ્ટેપ ફોર્મ્યુલા:",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                    res.auditSteps.forEachIndexed { idx, step ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SecondaryCream,
                            border = BorderStroke(0.8.dp, GoldBorderSoft),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${idx + 1}. $step",
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = Color(0xFF0F172A),
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showAuditDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen)
                ) {
                    Text("બંધ કરો", fontFamily = GujaratiFontFamily)
                }
            }
        )
    }

    // Send to Register / Diary Dialog
    if (showSendDialog && currentResult != null) {
        val res = currentResult!!
        val summary = buildExportSummary(res)
        AlertDialog(
            onDismissRequest = { showSendDialog = false },
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = "ક્યાં મોકલવું છે?",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            showSendDialog = false
                            onSaveToDiary(summary)
                            onShowMessage("ગણતરી દૈનિક ડાયરીમાં સેવ થઈ ગઈ.")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                        border = BorderStroke(1.dp, PrimaryGoldBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.MenuBook, contentDescription = null, tint = HeroPillGoldBg)
                        Spacer(Modifier.width(8.dp))
                        Text("દૈનિક ડાયરીમાં મોકલો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                    }
                    if (onSendToRegister != null) {
                        OutlinedButton(
                            onClick = {
                                showSendDialog = false
                                ReportAndExportEngine.copyToClipboard(context, res.title, summary)
                                onSendToRegister(summary)
                                onShowMessage("રજિસ્ટર ખુલ્યું — માપ કોપી થયેલ છે.")
                            },
                            border = BorderStroke(1.dp, HeaderRoyalGold),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = SecondaryCream),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Assignment, contentDescription = null, tint = HeaderDeepGreen)
                            Spacer(Modifier.width(8.dp))
                            Text("રજિસ્ટરમાં મોકલો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSendDialog = false }) {
                    Text("રદ કરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen)
                }
            }
        )
    }

    // PDF / Share Dialog
    if (showPdfShareDialog && currentResult != null) {
        val res = currentResult!!
        val summary = buildExportSummary(res)
        AlertDialog(
            onDismissRequest = { showPdfShareDialog = false },
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = "PDF / શેર",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = officerMetaFooter(),
                        fontFamily = GujaratiFontFamily,
                        fontSize = 11.5.sp,
                        color = Color(0xFF475569)
                    )
                    Button(
                        onClick = {
                            showPdfShareDialog = false
                            pdfLauncher.launch("KhodiyarRound_Measure_${System.currentTimeMillis()}.pdf")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                        border = BorderStroke(1.dp, PrimaryGoldBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = HeroPillGoldBg)
                        Spacer(Modifier.width(8.dp))
                        Text("PDF ડાઉનલોડ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            showPdfShareDialog = false
                            ReportAndExportEngine.openWhatsAppShare(context, summary)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text("WhatsApp પર શેર કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPdfShareDialog = false }) {
                    Text("બંધ કરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen)
                }
            }
        )
    }

    if (showLegalPreview && currentResult != null) {
        val res = currentResult!!
        val enriched = remember(res, officerName, beatName, roundName, rangeName) {
            res.copy(
                secondaryLines = res.secondaryLines + buildList {
                    if (officerName.isNotBlank()) add("અધિકારી" to officerName)
                    if (beatName.isNotBlank()) add("બીટ" to beatName)
                    if (roundName.isNotBlank()) add("રાઉન્ડ" to roundName)
                    if (rangeName.isNotBlank()) add("રેન્જ" to rangeName)
                }
            )
        }
        LegalReportPreviewDialog(
            document = remember(enriched) { LegalReportFormatter.buildSmartMeasureReport(enriched) },
            onDismiss = { showLegalPreview = false },
            onSaveToDiary = { text -> onSaveToDiary(text.take(1800)) },
            onShowMessage = onShowMessage
        )
    }
}
