package com.example.ui.measure

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.remote.CountedDotItem
import com.example.data.remote.GeminiMeasureCounter
import com.example.data.remote.GeminiWildlifeAnalyzer
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import com.example.util.LocationHelper
import com.example.util.SmartMeasureEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

private enum class LiveCamMode(val label: String) {
    MEASURE("લાઈવ માપન"),
    COUNT("લાઈવ ગણતરી")
}

private enum class LiveMeasureUnit(val label: String, val fromCm: Double) {
    CM("cm", 1.0),
    IN("in", 1.0 / 2.54),
    FT("ft", 1.0 / 30.48),
    M("m", 0.01)
}

private val LiveCountCategories = listOf("રોપા", "લાકડા", "પથ્થર", "પશુ", "થાંભલા", "પક્ષી")
private val LiveCreamSecondary = Color(0xFFF5F1E1)

@Composable
fun LiveCameraMeasureCountTab(
    tilt: PhoneTiltState,
    analyzer: GeminiWildlifeAnalyzer,
    officerName: String,
    beatName: String,
    rangeName: String,
    roundName: String,
    onResult: (SmartMeasureEngine.MeasureResult) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            onMessage("લાઈવ કેમેરા માટે CAMERA પરવાનગી જરૂરી છે.")
        }
    }

    var liveMode by remember { mutableStateOf(LiveCamMode.MEASURE) }
    var unit by remember { mutableStateOf(LiveMeasureUnit.CM) }
    var screenSpanCm by remember { mutableFloatStateOf(100f) } // calibrated width in cm
    var measurePoints by remember { mutableStateOf<List<Offset>>(emptyList()) } // normalized 0..1

    var countCategory by remember { mutableStateOf(LiveCountCategories.first()) }
    var liveDots by remember { mutableStateOf<List<CountedDotItem>>(emptyList()) }
    var isCountingAi by remember { mutableStateOf(false) }

    var frozenBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var isSavingPhoto by remember { mutableStateOf(false) }
    var overlaySize by remember { mutableStateOf(IntSize(1, 1)) }

    val aspectRatio = remember(overlaySize) {
        if (overlaySize.width > 0) overlaySize.height.toFloat() / overlaySize.width.toFloat() else 1.25f
    }

    // Compute live measurement metrics in cm / sq.cm
    val liveMeasureStats = remember(measurePoints, screenSpanCm, aspectRatio, unit) {
        computeLiveGeometry(measurePoints, screenSpanCm.toDouble(), aspectRatio.toDouble())
    }

    fun emitLiveMeasureResult() {
        val pts = measurePoints
        val stats = liveMeasureStats ?: return
        val u = unit
        if (pts.size == 2) {
            val valInUnit = stats.segmentCm * u.fromCm
            onResult(
                SmartMeasureEngine.MeasureResult(
                    title = "લાઈવ કેમેરા માપન (2-બિંદુ અંતર)",
                    primaryValue = SmartMeasureEngine.fmt(valInUnit, 2),
                    primaryUnit = u.label,
                    secondaryLines = listOf(
                        "સે.મી. (cm)" to "${SmartMeasureEngine.fmt(stats.segmentCm, 2)} cm",
                        "ઈંચ (in)" to "${SmartMeasureEngine.fmt(stats.segmentCm / 2.54, 2)} in",
                        "ફૂટ (ft)" to "${SmartMeasureEngine.fmt(stats.segmentCm / 30.48, 3)} ft",
                        "મીટર (m)" to "${SmartMeasureEngine.fmt(stats.segmentCm / 100.0, 3)} m",
                        "કેલિબ્રેટેડ સ્કેલ" to "પહોળાઈ = ${SmartMeasureEngine.fmt(screenSpanCm.toDouble(), 0)} cm",
                        "ફોન ખૂણો (Pitch)" to "${SmartMeasureEngine.fmt(tilt.elevationDeg.toDouble(), 1)}°"
                    ),
                    accuracyBadge = "લાઈવ કેલિબ્રેટેડ સ્કેલ",
                    isExactMath = false,
                    auditSteps = listOf(
                        "કેલિબ્રેટેડ સ્ક્રીન પહોળાઈ: ${SmartMeasureEngine.fmt(screenSpanCm.toDouble(), 1)} cm",
                        "2 બિંદુ વચ્ચેનું અંતર: ${SmartMeasureEngine.fmt(stats.segmentCm, 2)} cm (${SmartMeasureEngine.fmt(stats.segmentCm / 30.48, 3)} ft)",
                        "ચોક્કસ કાયદાકીય માપ માટે 'ફોટો માપન' માં ATM/A4/પટ્ટી રેફરન્સ વાપરો."
                    ),
                    modeTag = "LIVE_MEASURE"
                )
            )
        } else if (pts.size >= 3) {
            val sqFt = stats.areaSqM * 10.7639104167
            val perimInUnit = stats.perimeterCm * u.fromCm
            onResult(
                SmartMeasureEngine.MeasureResult(
                    title = "લાઈવ કેમેરા ક્ષેત્રફળ (${pts.size} બિંદુ)",
                    primaryValue = SmartMeasureEngine.fmt(stats.areaSqM, 3),
                    primaryUnit = "sq.m",
                    secondaryLines = listOf(
                        "ચો.ફૂટ (sq.ft)" to "${SmartMeasureEngine.fmt(sqFt, 2)} ft²",
                        "પરિમિતિ / ઘેરાવો" to "${SmartMeasureEngine.fmt(perimInUnit, 2)} ${u.label}",
                        "કેલિબ્રેટેડ સ્કેલ" to "પહોળાઈ = ${SmartMeasureEngine.fmt(screenSpanCm.toDouble(), 0)} cm"
                    ),
                    accuracyBadge = "લાઈવ કેલિબ્રેટેડ સ્કેલ",
                    isExactMath = false,
                    auditSteps = listOf(
                        "કેલિબ્રેટેડ સ્ક્રીન પહોળાઈ: ${SmartMeasureEngine.fmt(screenSpanCm.toDouble(), 1)} cm",
                        "બહુકોણ (${pts.size} બિંદુ) નું Shoelace ક્ષેત્રફળ: ${SmartMeasureEngine.fmt(stats.areaSqM, 4)} sq.m",
                        "પરિમિતિ / ઘેરાવો: ${SmartMeasureEngine.fmt(stats.perimeterCm, 2)} cm"
                    ),
                    modeTag = "LIVE_AREA"
                )
            )
        }
    }

    fun emitLiveCountResult() {
        onResult(
            SmartMeasureEngine.MeasureResult(
                title = "લાઈવ ગણતરી ($countCategory)",
                primaryValue = "${liveDots.size}",
                primaryUnit = "નંગ",
                secondaryLines = listOf(
                    "શ્રેણી" to countCategory,
                    "મોડ" to if (frozenBitmap != null) "ફ્રીઝ ફ્રેમ (ચકાસેલ)" else "લાઈવ કેમેરા"
                ),
                accuracyBadge = "લાઈવ વેરિફાઈડ ગણતરી",
                isExactMath = false,
                auditSteps = listOf(
                    "કુલ નોંધાયેલ $countCategory: ${liveDots.size} નંગ",
                    "ટેપ કરીને +1 ઉમેરો અને નંબર ડોટ પર ટેપ કરીને -1 કરો."
                ),
                modeTag = "LIVE_COUNT"
            )
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.45f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Mode Switch (લાઈવ માપન | લાઈવ ગણતરી)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiveCamMode.entries.forEach { m ->
                    val sel = liveMode == m
                    Surface(
                        onClick = { liveMode = m },
                        shape = RoundedCornerShape(12.dp),
                        color = if (sel) HeaderDeepGreen else LiveCreamSecondary,
                        border = BorderStroke(1.dp, if (sel) HeaderRoyalGold else HeaderRoyalGold.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("live_mode_${m.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (m == LiveCamMode.MEASURE) Icons.Filled.Straighten else Icons.Filled.FormatListNumbered,
                                contentDescription = null,
                                tint = if (sel) HeroPillGoldBg else HeaderDeepGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = m.label,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) Color.White else HeaderDeepGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (liveMode == LiveCamMode.COUNT) {
                // Category quick-select chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LiveCountCategories.forEach { cat ->
                        val sel = countCategory == cat
                        FilterChip(
                            selected = sel,
                            onClick = { countCategory = cat },
                            label = {
                                Text(
                                    text = cat,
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
            } else {
                // Unit chips + calibrated width adjuster
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiveMeasureUnit.entries.forEach { u ->
                        val sel = unit == u
                        FilterChip(
                            selected = sel,
                            onClick = { unit = u },
                            label = {
                                Text(
                                    text = u.label,
                                    fontFamily = HeaderEnglishSansFamily,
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
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "સ્કેલ: ${screenSpanCm.toInt()} cm",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = HeaderDeepGreen
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "સ્ક્રીન પહોળાઈ:",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 11.sp,
                        color = Color(0xFF475569)
                    )
                    listOf(30f to "30cm", 50f to "50cm", 100f to "1m", 200f to "2m", 500f to "5m").forEach { (cm, lbl) ->
                        val sel = abs(screenSpanCm - cm) < 0.5f
                        Surface(
                            onClick = { screenSpanCm = cm },
                            shape = RoundedCornerShape(999.dp),
                            color = if (sel) HeaderDeepGreen else LiveCreamSecondary,
                            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.6f)),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = lbl,
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) HeroPillGoldBg else HeaderDeepGreen
                                )
                            }
                        }
                    }
                }
            }

            // Camera Preview / Frozen Frame + Interactive AR/Count Overlay
            if (!hasCameraPermission) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = LiveCreamSecondary,
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VideocamOff,
                            contentDescription = "કેમેરા પરવાનગી નથી",
                            tint = HeaderDeepGreen,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "લાઈવ કેમેરા શરૂ કરવા માટે પરવાનગી આપો",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "રિયલ-ટાઈમ માપન અને લાઈવ ગણતરી માટે કેમેરા એક્સેસ જરૂરી છે.",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            color = Color(0xFF475569)
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("live_camera_permission_btn")
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = HeroPillGoldBg)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "કેમેરા શરૂ કરો",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(390.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                        .onSizeChanged { overlaySize = it }
                ) {
                    val fBmp = frozenBitmap
                    if (fBmp != null) {
                        Image(
                            bitmap = fBmp.asImageBitmap(),
                            contentDescription = "ફ્રીઝ કરેલો કેમેરા ફોટો",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                PreviewView(ctx).apply {
                                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                    scaleType = PreviewView.ScaleType.FILL_CENTER
                                    previewViewRef = this
                                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                                    providerFuture.addListener({
                                        runCatching {
                                            val provider = providerFuture.get()
                                            val preview = Preview.Builder().build().also {
                                                it.surfaceProvider = surfaceProvider
                                            }
                                            provider.unbindAll()
                                            provider.bindToLifecycle(
                                                lifecycleOwner,
                                                CameraSelector.DEFAULT_BACK_CAMERA,
                                                preview
                                            )
                                            cameraError = null
                                        }.onFailure { err ->
                                            cameraError = err.localizedMessage ?: "કેમેરા શરૂ થઈ શક્યો નથી."
                                        }
                                    }, ContextCompat.getMainExecutor(ctx))
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Interactive AR Grid / Measurement / Count Overlay
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(liveMode, liveDots, measurePoints) {
                                detectTapGestures { pos ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    val nx = (pos.x / w).coerceIn(0.02f, 0.98f)
                                    val ny = (pos.y / h).coerceIn(0.02f, 0.98f)
                                    if (liveMode == LiveCamMode.MEASURE) {
                                        if (measurePoints.size < 4) {
                                            measurePoints = measurePoints + Offset(nx, ny)
                                        } else {
                                            measurePoints = listOf(Offset(nx, ny))
                                        }
                                    } else {
                                        val hitIdx = liveDots.indexOfFirst { d ->
                                            hypot(d.x * w - pos.x, d.y * h - pos.y) <= 34f
                                        }
                                        if (hitIdx >= 0) {
                                            liveDots = liveDots.toMutableList()
                                                .also { it.removeAt(hitIdx) }
                                                .mapIndexed { i, item -> item.copy(id = i + 1) }
                                        } else {
                                            liveDots = liveDots + CountedDotItem(
                                                id = liveDots.size + 1,
                                                x = nx,
                                                y = ny,
                                                label = countCategory
                                            )
                                        }
                                    }
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        if (liveMode == LiveCamMode.MEASURE) {
                            // Subtle AR optical grid
                            val gridColor = Color.White.copy(alpha = 0.22f)
                            val cols = 6
                            val rows = 8
                            for (i in 1 until cols) {
                                val x = w * i / cols
                                drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                            }
                            for (j in 1 until rows) {
                                val y = h * j / rows
                                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                            }
                            // Center crosshair target
                            val cx = w / 2f
                            val cy = h / 2f
                            drawLine(HeroPillGoldBg.copy(alpha = 0.85f), Offset(cx - 22f, cy), Offset(cx + 22f, cy), strokeWidth = 2.5f)
                            drawLine(HeroPillGoldBg.copy(alpha = 0.85f), Offset(cx, cy - 22f), Offset(cx, cy + 22f), strokeWidth = 2.5f)
                            drawCircle(HeroPillGoldBg, radius = 6f, center = Offset(cx, cy), style = Stroke(width = 2f))

                            val pxPts = measurePoints.map { Offset(it.x * w, it.y * h) }
                            if (pxPts.size >= 3) {
                                val poly = Path().apply {
                                    moveTo(pxPts.first().x, pxPts.first().y)
                                    for (i in 1 until pxPts.size) lineTo(pxPts[i].x, pxPts[i].y)
                                    close()
                                }
                                drawPath(poly, color = HeroPillGoldBg.copy(alpha = 0.24f))
                                drawPath(poly, color = HeroPillGoldBg, style = Stroke(width = 5f))
                            }
                            for (i in 0 until pxPts.size - 1) {
                                val a = pxPts[i]
                                val b = pxPts[i + 1]
                                drawLine(
                                    color = HeaderRoyalGold,
                                    start = a,
                                    end = b,
                                    strokeWidth = 6f,
                                    pathEffect = if (pxPts.size == 2) PathEffect.dashPathEffect(floatArrayOf(14f, 8f)) else null
                                )
                                val segCm = hypot(
                                    (measurePoints[i + 1].x - measurePoints[i].x) * screenSpanCm,
                                    (measurePoints[i + 1].y - measurePoints[i].y) * screenSpanCm * aspectRatio
                                )
                                val txt = "${SmartMeasureEngine.fmt(segCm * unit.fromCm, 1)} ${unit.label}"
                                val mid = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f - 12f)
                                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(215, 11, 54, 36) }
                                val tPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = android.graphics.Color.rgb(235, 209, 126)
                                    textSize = 30f
                                    typeface = Typeface.DEFAULT_BOLD
                                    textAlign = Paint.Align.CENTER
                                }
                                val tw = tPaint.measureText(txt) + 22f
                                drawContext.canvas.nativeCanvas.drawRoundRect(
                                    RectF(mid.x - tw / 2f, mid.y - 32f, mid.x + tw / 2f, mid.y + 8f),
                                    12f, 12f, bgPaint
                                )
                                drawContext.canvas.nativeCanvas.drawText(txt, mid.x, mid.y - 3f, tPaint)
                            }
                            pxPts.forEachIndexed { idx, pt ->
                                drawCircle(HeaderDeepGreen, radius = 18f, center = pt)
                                drawCircle(HeroPillGoldBg, radius = 18f, center = pt, style = Stroke(width = 4f))
                                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = android.graphics.Color.WHITE
                                    textSize = 24f
                                    typeface = Typeface.DEFAULT_BOLD
                                    textAlign = Paint.Align.CENTER
                                }
                                drawContext.canvas.nativeCanvas.drawText("${idx + 1}", pt.x, pt.y + 8f, p)
                            }
                        } else {
                            // Numbered count dots overlay
                            val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.argb(225, 11, 54, 36)
                            }
                            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.rgb(235, 209, 126)
                                style = Paint.Style.STROKE
                                strokeWidth = 4f
                            }
                            val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.WHITE
                                textSize = 24f
                                typeface = Typeface.DEFAULT_BOLD
                                textAlign = Paint.Align.CENTER
                            }
                            liveDots.forEachIndexed { idx, d ->
                                val px = d.x * w
                                val py = d.y * h
                                drawContext.canvas.nativeCanvas.drawCircle(px, py, 20f, circlePaint)
                                drawContext.canvas.nativeCanvas.drawCircle(px, py, 20f, strokePaint)
                                drawContext.canvas.nativeCanvas.drawText("${idx + 1}", px, py + 8f, txtPaint)
                            }
                        }
                    }

                    // Top Floating Telemetry Overlay (Bubble level + pitch OR Live Total Counter)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = HeaderDeepGreen.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, HeaderRoyalGold)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (tilt.isPerfectLevel) Color(0xFF4ADE80) else HeroPillGoldBg)
                                )
                                Text(
                                    text = if (tilt.isPerfectLevel) "લેવલ ✓" else "ઝુકાવ",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "${SmartMeasureEngine.fmt(tilt.elevationDeg.toDouble(), 1)}°",
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = HeroPillGoldBg
                                )
                            }
                        }

                        if (liveMode == LiveCamMode.COUNT) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = HeaderDeepGreen.copy(alpha = 0.92f),
                                border = BorderStroke(1.5.dp, HeaderRoyalGold)
                            ) {
                                Text(
                                    text = "$countCategory: ${liveDots.size}",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = HeroPillGoldBg,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        } else if (liveMeasureStats != null) {
                            val badgeTxt = if (measurePoints.size >= 3) {
                                "${SmartMeasureEngine.fmt(liveMeasureStats.areaSqM, 2)} sq.m"
                            } else {
                                "${SmartMeasureEngine.fmt(liveMeasureStats.segmentCm * unit.fromCm, 1)} ${unit.label}"
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = HeaderDeepGreen.copy(alpha = 0.92f),
                                border = BorderStroke(1.5.dp, HeaderRoyalGold)
                            ) {
                                Text(
                                    text = badgeTxt,
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = HeroPillGoldBg,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // Frozen indicator badge at bottom left
                    if (fBmp != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFB45309).copy(alpha = 0.92f),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "ફ્રીઝ ફ્રેમ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    cameraError?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFB91C1C).copy(alpha = 0.9f),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(16.dp)
                        ) {
                            Text(
                                text = err,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                color = Color.White,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // Helper caption
                Text(
                    text = if (liveMode == LiveCamMode.MEASURE) {
                        "ટેપ કરો અથવા '+' બટનથી બિંદુ મૂકો: 2 બિંદુ = અંતર | 3–4 બિંદુ = ક્ષેત્રફળ & પરિમિતિ."
                    } else {
                        "ખાલી જગ્યાએ ટેપ = +1 | નંબર ડોટ પર ટેપ = -1. ચોકસાઈ માટે 'ફ્રીઝ' કરો."
                    },
                    fontFamily = GujaratiFontFamily,
                    fontSize = 11.5.sp,
                    color = Color(0xFF475569)
                )

                // Control Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (liveMode == LiveCamMode.MEASURE) {
                        Button(
                            onClick = {
                                if (measurePoints.size < 4) {
                                    measurePoints = measurePoints + Offset(0.5f, 0.5f)
                                } else {
                                    measurePoints = listOf(Offset(0.5f, 0.5f))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("live_add_point_btn")
                        ) {
                            Icon(Icons.Filled.AddCircleOutline, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("+ બિંદુ (${measurePoints.size}/4)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color.White)
                        }
                        OutlinedButton(
                            onClick = {
                                if (measurePoints.isNotEmpty()) measurePoints = measurePoints.dropLast(1)
                            },
                            border = BorderStroke(1.dp, HeaderRoyalGold),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = LiveCreamSecondary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "પાછલું બિંદુ હટાવો", tint = HeaderDeepGreen)
                        }
                        OutlinedButton(
                            onClick = { measurePoints = emptyList() },
                            border = BorderStroke(1.dp, Color(0xFFB91C1C).copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("સાફ", fontFamily = GujaratiFontFamily, color = Color(0xFFB91C1C), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    } else {
                        Button(
                            onClick = {
                                if (frozenBitmap != null) {
                                    frozenBitmap = null
                                } else {
                                    val snap = previewViewRef?.bitmap
                                    if (snap != null) {
                                        frozenBitmap = snap
                                        onMessage("ફ્રેમ ફ્રીઝ થઈ — હવે ટેપ કરીને ગણતરી સુધારો.")
                                    } else {
                                        onMessage("કેમેરા ફ્રેમ ઉપલબ્ધ નથી.")
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (frozenBitmap != null) Color(0xFFB45309) else HeaderDeepGreen
                            ),
                            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("live_freeze_btn")
                        ) {
                            Icon(
                                imageVector = if (frozenBitmap != null) Icons.Filled.PlayArrow else Icons.Filled.PauseCircle,
                                contentDescription = null,
                                tint = HeroPillGoldBg,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (frozenBitmap != null) "લાઈવ ચાલુ કરો" else "ફ્રીઝ (Freeze)",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = Color.White
                            )
                        }
                        OutlinedButton(
                            onClick = { liveDots = emptyList() },
                            border = BorderStroke(1.dp, Color(0xFFB91C1C).copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("સાફ", fontFamily = GujaratiFontFamily, color = Color(0xFFB91C1C), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                // Gemini AI Count on Frozen Frame
                if (liveMode == LiveCamMode.COUNT && frozenBitmap != null) {
                    OutlinedButton(
                        onClick = {
                            val bmp = frozenBitmap ?: return@OutlinedButton
                            isCountingAi = true
                            scope.launch {
                                val res = GeminiMeasureCounter.countObjectsInBitmap(analyzer, bmp, countCategory)
                                isCountingAi = false
                                res.onSuccess { data ->
                                    liveDots = data.items
                                    emitLiveCountResult()
                                    onMessage("AI ગણતરી પૂર્ણ: ${data.items.size} $countCategory")
                                }.onFailure { err ->
                                    onMessage(err.localizedMessage ?: "AI ગણતરીમાં ભૂલ આવી.")
                                }
                            }
                        },
                        enabled = !isCountingAi,
                        border = BorderStroke(1.dp, HeaderRoyalGold),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = LiveCreamSecondary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        if (isCountingAi) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = HeaderDeepGreen, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "ફ્રીઝ ફોટો પર Gemini AI ગણતરી",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen,
                            fontSize = 12.5.sp
                        )
                    }
                }

                // Publish Result Button
                Button(
                    onClick = {
                        if (liveMode == LiveCamMode.MEASURE) {
                            if (measurePoints.size < 2) {
                                onMessage("ઓછામાં ઓછા 2 બિંદુ મૂકો.")
                            } else {
                                emitLiveMeasureResult()
                            }
                        } else {
                            emitLiveCountResult()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                    border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("live_publish_result_btn")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (liveMode == LiveCamMode.MEASURE) "લાઈવ માપ પરિણામ બનાવો" else "ગણતરી પરિણામ બનાવો (${liveDots.size})",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                // Save Annotated Watermark Photo
                OutlinedButton(
                    onClick = {
                        if (isSavingPhoto) return@OutlinedButton
                        val baseBmp = frozenBitmap ?: previewViewRef?.bitmap
                        if (baseBmp == null) {
                            onMessage("ફોટો કેપ્ચર કરવા માટે કેમેરા તૈયાર નથી.")
                            return@OutlinedButton
                        }
                        isSavingPhoto = true
                        scope.launch {
                            val gps = runCatching {
                                if (LocationHelper.hasLocationPermission(context)) {
                                    LocationHelper.getCurrentLocation(context)
                                } else null
                            }.getOrNull()
                            val savedLabel = withContext(Dispatchers.IO) {
                                saveAnnotatedLivePhoto(
                                    context = context,
                                    baseBitmap = baseBmp,
                                    liveMode = liveMode,
                                    measurePoints = measurePoints,
                                    dots = liveDots,
                                    unit = unit,
                                    screenSpanCm = screenSpanCm,
                                    aspectRatio = aspectRatio,
                                    countCategory = countCategory,
                                    gpsText = gps?.formatText() ?: "GPS ઉપલબ્ધ નથી",
                                    officerName = officerName,
                                    beatName = beatName,
                                    rangeName = rangeName,
                                    roundName = roundName
                                )
                            }
                            isSavingPhoto = false
                            if (savedLabel != null) {
                                onMessage("વોટરમાર્ક ફોટો સેવ થયો: $savedLabel")
                            } else {
                                onMessage("વોટરમાર્ક ફોટો સેવ કરવામાં ભૂલ આવી.")
                            }
                        }
                    },
                    enabled = !isSavingPhoto,
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = LiveCreamSecondary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("live_save_watermark_photo_btn")
                ) {
                    if (isSavingPhoto) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = HeaderDeepGreen, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Download, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "લાઈવ વોટરમાર્ક ફોટો સેવ કરો",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = HeaderDeepGreen
                    )
                }
            }
        }
    }
}

private data class LiveGeometryStats(
    val segmentCm: Double,
    val perimeterCm: Double,
    val areaSqM: Double
)

private fun computeLiveGeometry(
    points: List<Offset>,
    screenWidthCm: Double,
    aspectRatio: Double
): LiveGeometryStats? {
    if (points.size < 2) return null
    val cmPts = points.map { Pair(it.x * screenWidthCm, it.y * screenWidthCm * aspectRatio) }
    val firstSeg = hypot(cmPts[1].first - cmPts[0].first, cmPts[1].second - cmPts[0].second)
    if (points.size == 2) {
        return LiveGeometryStats(segmentCm = firstSeg, perimeterCm = firstSeg, areaSqM = 0.0)
    }
    var perim = 0.0
    var shoelace = 0.0
    for (i in cmPts.indices) {
        val j = (i + 1) % cmPts.size
        perim += hypot(cmPts[j].first - cmPts[i].first, cmPts[j].second - cmPts[i].second)
        shoelace += (cmPts[i].first * cmPts[j].second) - (cmPts[j].first * cmPts[i].second)
    }
    val areaSqCm = abs(shoelace) / 2.0
    return LiveGeometryStats(
        segmentCm = firstSeg,
        perimeterCm = perim,
        areaSqM = areaSqCm / 10000.0
    )
}

private fun saveAnnotatedLivePhoto(
    context: Context,
    baseBitmap: Bitmap,
    liveMode: LiveCamMode,
    measurePoints: List<Offset>,
    dots: List<CountedDotItem>,
    unit: LiveMeasureUnit,
    screenSpanCm: Float,
    aspectRatio: Float,
    countCategory: String,
    gpsText: String,
    officerName: String,
    beatName: String,
    rangeName: String,
    roundName: String
): String? {
    return runCatching {
        val mutable = baseBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = AndroidCanvas(mutable)
        val w = mutable.width.toFloat()
        val h = mutable.height.toFloat()

        // Draw overlays onto bitmap
        if (liveMode == LiveCamMode.MEASURE && measurePoints.isNotEmpty()) {
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(212, 175, 55)
                strokeWidth = (w * 0.008f).coerceAtLeast(4f)
                style = Paint.Style.STROKE
            }
            val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(11, 54, 36) }
            val dotTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = (w * 0.03f).coerceAtLeast(20f)
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val pxPts = measurePoints.map { Offset(it.x * w, it.y * h) }
            for (i in 0 until pxPts.size - 1) {
                canvas.drawLine(pxPts[i].x, pxPts[i].y, pxPts[i + 1].x, pxPts[i + 1].y, linePaint)
            }
            if (pxPts.size >= 3) {
                canvas.drawLine(pxPts.last().x, pxPts.last().y, pxPts.first().x, pxPts.first().y, linePaint)
            }
            val r = (w * 0.025f).coerceAtLeast(16f)
            pxPts.forEachIndexed { idx, p ->
                canvas.drawCircle(p.x, p.y, r, dotFill)
                canvas.drawCircle(p.x, p.y, r, linePaint)
                canvas.drawText("${idx + 1}", p.x, p.y + r * 0.35f, dotTxt)
            }
        } else if (liveMode == LiveCamMode.COUNT && dots.isNotEmpty()) {
            val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(230, 11, 54, 36) }
            val dotRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(235, 209, 126)
                style = Paint.Style.STROKE
                strokeWidth = (w * 0.006f).coerceAtLeast(3f)
            }
            val dotTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = (w * 0.028f).coerceAtLeast(18f)
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val r = (w * 0.024f).coerceAtLeast(16f)
            dots.forEachIndexed { idx, d ->
                val px = d.x * w
                val py = d.y * h
                canvas.drawCircle(px, py, r, dotFill)
                canvas.drawCircle(px, py, r, dotRing)
                canvas.drawText("${idx + 1}", px, py + r * 0.35f, dotTxt)
            }
        }

        // Bottom official Khodiyar Round watermark bar
        val barH = (h * 0.16f).coerceAtLeast(120f)
        val barBg = Paint().apply { color = android.graphics.Color.argb(235, 11, 54, 36) }
        val goldLine = Paint().apply {
            color = android.graphics.Color.rgb(212, 175, 55)
            strokeWidth = 5f
        }
        canvas.drawRect(0f, h - barH, w, h, barBg)
        canvas.drawLine(0f, h - barH, w, h - barH, goldLine)

        val now = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(Date())
        val statsText = if (liveMode == LiveCamMode.MEASURE) {
            val st = computeLiveGeometry(measurePoints, screenSpanCm.toDouble(), aspectRatio.toDouble())
            if (st != null && measurePoints.size >= 3) {
                "ક્ષેત્રફળ: ${SmartMeasureEngine.fmt(st.areaSqM, 2)} sq.m | પરિમિતિ: ${SmartMeasureEngine.fmt(st.perimeterCm * unit.fromCm, 1)} ${unit.label}"
            } else if (st != null) {
                "માપ: ${SmartMeasureEngine.fmt(st.segmentCm * unit.fromCm, 2)} ${unit.label} (સ્કેલ ${screenSpanCm.toInt()}cm)"
            } else {
                "લાઈવ કેમેરા માપન"
            }
        } else {
            "લાઈવ ગણતરી ($countCategory): ${dots.size} નંગ"
        }

        val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(235, 209, 126)
            textSize = (barH * 0.22f).coerceIn(18f, 38f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val bodyP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = (barH * 0.16f).coerceIn(14f, 28f)
        }
        val pad = 20f
        val y0 = h - barH + barH * 0.28f
        canvas.drawText(statsText, pad, y0, titleP)
        canvas.drawText("GPS: $gpsText  |  $now", pad, y0 + barH * 0.26f, bodyP)
        val locationLine = listOf(officerName, beatName, roundName, rangeName)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank { "Khodiyar Round Field Staff" }
        canvas.drawText(locationLine, pad, y0 + barH * 0.48f, bodyP)
        canvas.drawText("Generated by Khodiyar Round", pad, h - barH * 0.08f, titleP.apply {
            textSize = (barH * 0.13f).coerceIn(12f, 22f)
        })

        val fileName = "KhodiyarRound_LiveMeasure_${System.currentTimeMillis()}.jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/KhodiyarRound")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    mutable.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
                return@runCatching fileName
            }
        }
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "KhodiyarRound")
        dir.mkdirs()
        val outFile = File(dir, fileName)
        FileOutputStream(outFile).use { mutable.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        fileName
    }.getOrNull()
}
