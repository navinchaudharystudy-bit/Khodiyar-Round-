package com.example.ui.measure

import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.CountedDotItem
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.util.SmartMeasureEngine
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class PhoneTiltState(
    /** Pitch angle (degrees) for clinometer: 0 = horizontal, +90 = straight up, -90 = straight down */
    val elevationDeg: Float = 0f,
    /** Beta flat tilt relative to table surface (degrees) */
    val flatBetaDeg: Float = 0f,
    /** Gamma roll tilt (degrees) */
    val flatGammaDeg: Float = 0f,
    val isPerfectLevel: Boolean = false
)

@Composable
fun rememberPhoneTiltState(): PhoneTiltState {
    val context = LocalContext.current
    var state by remember { mutableStateOf(PhoneTiltState()) }
    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || accel == null) {
            return@DisposableEffect onDispose {}
        }
        var ax = 0f
        var ay = 0f
        var az = 9.8f
        val alpha = 0.16f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                ax += alpha * (event.values[0] - ax)
                ay += alpha * (event.values[1] - ay)
                az += alpha * (event.values[2] - az)
                // Flat table bubble angles (for top-down camera photo)
                val flatBeta = Math.toDegrees(atan2(ay.toDouble(), sqrt((ax * ax + az * az).toDouble()))).toFloat()
                val flatGamma = Math.toDegrees(atan2(ax.toDouble(), sqrt((ay * ay + az * az).toDouble()))).toFloat()
                // Upright clinometer elevation (looking straight along top edge of phone)
                val elev = Math.toDegrees(atan2(-az.toDouble(), sqrt((ax * ax + ay * ay).toDouble()))).toFloat()
                val leveled = abs(flatBeta) <= 1.5f && abs(flatGamma) <= 1.5f
                state = PhoneTiltState(
                    elevationDeg = elev,
                    flatBetaDeg = flatBeta,
                    flatGammaDeg = flatGamma,
                    isPerfectLevel = leveled
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }
    return state
}

@Composable
fun LiveTiltLevelStrip(
    tilt: PhoneTiltState,
    modifier: Modifier = Modifier
) {
    val bgColor = if (tilt.isPerfectLevel) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
    val borderColor = if (tilt.isPerfectLevel) Color(0xFF15803D) else HeaderRoyalGold
    val accent = if (tilt.isPerfectLevel) Color(0xFF15803D) else Color(0xFF92400E)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Mini bubble level circle
            Canvas(modifier = Modifier.size(34.dp)) {
                val r = size.minDimension / 2f
                val cx = r
                val cy = r
                drawCircle(color = Color.White, radius = r)
                drawCircle(color = borderColor, radius = r, style = Stroke(width = 2.dp.toPx()))
                // crosshair
                drawLine(borderColor.copy(alpha = 0.5f), Offset(cx - r * 0.7f, cy), Offset(cx + r * 0.7f, cy), 1.dp.toPx())
                drawLine(borderColor.copy(alpha = 0.5f), Offset(cx, cy - r * 0.7f), Offset(cx, cy + r * 0.7f), 1.dp.toPx())
                val bx = (cx - (tilt.flatGammaDeg / 15f).coerceIn(-1f, 1f) * (r * 0.6f))
                val by = (cy + (tilt.flatBetaDeg / 15f).coerceIn(-1f, 1f) * (r * 0.6f))
                drawCircle(color = accent, radius = 5.dp.toPx(), center = Offset(bx, by))
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (tilt.isPerfectLevel) Icons.Filled.CheckCircle else Icons.Filled.ScreenRotation,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (tilt.isPerfectLevel) "✓ પરફેક્ટ લેવલ (0° ± 1.5°)" else "ફોનને સીધો રાખો (બબલ કેન્દ્રમાં લાવો)",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
                Text(
                    text = "β ${SmartMeasureEngine.fmt(tilt.flatBetaDeg.toDouble(), 1)}°  •  γ ${SmartMeasureEngine.fmt(tilt.flatGammaDeg.toDouble(), 1)}°",
                    fontFamily = HeaderEnglishSansFamily,
                    fontSize = 11.sp,
                    color = accent.copy(alpha = 0.9f)
                )
            }
        }
    }
}

/**
 * Interactive calibrated photo canvas with:
 * - Reference endpoints (gold R1-R2)
 * - Target endpoints (emerald T1-T2)
 * - Optional 4-point Homography perspective quad (Q1..Q4)
 * - 3x Zoom Circular Magnifier Loupe with '+' crosshair above finger while dragging!
 */
@Composable
fun CalibratedPhotoMeasureCanvas(
    bitmap: Bitmap,
    perspectiveMode: Boolean,
    refStart: Offset,
    refEnd: Offset,
    targetStart: Offset,
    targetEnd: Offset,
    quadPoints: List<Offset>,
    onUpdateRefStart: (Offset) -> Unit,
    onUpdateRefEnd: (Offset) -> Unit,
    onUpdateTargetStart: (Offset) -> Unit,
    onUpdateTargetEnd: (Offset) -> Unit,
    onUpdateQuadPoint: (Int, Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    var activeHandle by remember { mutableStateOf<String?>(null) }
    var activeFingerNorm by remember { mutableStateOf<Offset?>(null) }

    val currentRefStart by rememberUpdatedState(refStart)
    val currentRefEnd by rememberUpdatedState(refEnd)
    val currentTargetStart by rememberUpdatedState(targetStart)
    val currentTargetEnd by rememberUpdatedState(targetEnd)
    val currentQuad by rememberUpdatedState(quadPoints)
    val currentPerspMode by rememberUpdatedState(perspectiveMode)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio((bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()).coerceIn(0.65f, 1.85f))
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0F172A))
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { down ->
                        val w = canvasSize.width.coerceAtLeast(1).toFloat()
                        val h = canvasSize.height.coerceAtLeast(1).toFloat()
                        val norm = Offset((down.x / w).coerceIn(0f, 1f), (down.y / h).coerceIn(0f, 1f))
                        val candidates = buildList {
                            if (currentPerspMode) {
                                currentQuad.forEachIndexed { idx, pt -> add("Q$idx" to pt) }
                            } else {
                                add("R1" to currentRefStart)
                                add("R2" to currentRefEnd)
                            }
                            add("T1" to currentTargetStart)
                            add("T2" to currentTargetEnd)
                        }
                        val nearest = candidates.minByOrNull { (_, pt) ->
                            hypot((pt.x - norm.x) * w, (pt.y - norm.y) * h)
                        }
                        if (nearest != null) {
                            val distPx = hypot((nearest.second.x - norm.x) * w, (nearest.second.y - norm.y) * h)
                            if (distPx <= 110f) {
                                activeHandle = nearest.first
                                activeFingerNorm = nearest.second
                            }
                        }
                    },
                    onDragEnd = {
                        activeHandle = null
                        activeFingerNorm = null
                    },
                    onDragCancel = {
                        activeHandle = null
                        activeFingerNorm = null
                    },
                    onDrag = { change, _ ->
                        val handle = activeHandle ?: return@detectDragGestures
                        change.consume()
                        val w = canvasSize.width.coerceAtLeast(1).toFloat()
                        val h = canvasSize.height.coerceAtLeast(1).toFloat()
                        val nx = (change.position.x / w).coerceIn(0.01f, 0.99f)
                        val ny = (change.position.y / h).coerceIn(0.01f, 0.99f)
                        val np = Offset(nx, ny)
                        activeFingerNorm = np
                        when (handle) {
                            "R1" -> onUpdateRefStart(np)
                            "R2" -> onUpdateRefEnd(np)
                            "T1" -> onUpdateTargetStart(np)
                            "T2" -> onUpdateTargetEnd(np)
                            "Q0" -> onUpdateQuadPoint(0, np)
                            "Q1" -> onUpdateQuadPoint(1, np)
                            "Q2" -> onUpdateQuadPoint(2, np)
                            "Q3" -> onUpdateQuadPoint(3, np)
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(w.roundToInt(), h.roundToInt())
            )

            fun px(n: Offset) = Offset(n.x * w, n.y * h)

            val textPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = 11.sp.toPx()
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                color = android.graphics.Color.WHITE
            }

            if (perspectiveMode && quadPoints.size == 4) {
                val pts = quadPoints.map { px(it) }
                val quadPath = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    lineTo(pts[1].x, pts[1].y)
                    lineTo(pts[2].x, pts[2].y)
                    lineTo(pts[3].x, pts[3].y)
                    close()
                }
                drawPath(quadPath, color = HeaderRoyalGold.copy(alpha = 0.16f))
                drawPath(quadPath, color = HeaderRoyalGold, style = Stroke(width = 2.4.dp.toPx()))
                pts.forEachIndexed { idx, p ->
                    drawCircle(color = HeaderRoyalGold, radius = 12.dp.toPx(), center = p)
                    drawCircle(color = Color.White, radius = 12.dp.toPx(), center = p, style = Stroke(2.dp.toPx()))
                    drawContext.canvas.nativeCanvas.drawText(
                        "Q${idx + 1}", p.x, p.y + 4.dp.toPx(),
                        textPaint.apply { color = android.graphics.Color.rgb(11, 54, 36) }
                    )
                }
            } else {
                val r1 = px(refStart)
                val r2 = px(refEnd)
                drawLine(color = HeaderRoyalGold, start = r1, end = r2, strokeWidth = 3.dp.toPx())
                listOf("R1" to r1, "R2" to r2).forEach { (lbl, p) ->
                    drawCircle(color = HeaderRoyalGold, radius = 12.dp.toPx(), center = p)
                    drawCircle(color = Color.White, radius = 12.dp.toPx(), center = p, style = Stroke(2.dp.toPx()))
                    drawContext.canvas.nativeCanvas.drawText(
                        lbl, p.x, p.y + 4.dp.toPx(),
                        textPaint.apply { color = android.graphics.Color.rgb(11, 54, 36) }
                    )
                }
            }

            // Target measurement line (emerald green)
            val t1 = px(targetStart)
            val t2 = px(targetEnd)
            drawLine(color = Color(0xFF10B981), start = t1, end = t2, strokeWidth = 3.2.dp.toPx())
            listOf("T1" to t1, "T2" to t2).forEach { (lbl, p) ->
                drawCircle(color = HeaderDeepGreen, radius = 12.dp.toPx(), center = p)
                drawCircle(color = Color(0xFF34D399), radius = 12.dp.toPx(), center = p, style = Stroke(2.2.dp.toPx()))
                drawContext.canvas.nativeCanvas.drawText(
                    lbl, p.x, p.y + 4.dp.toPx(),
                    textPaint.apply { color = android.graphics.Color.WHITE }
                )
            }

            // 3x Zoom Circular Magnifier Loupe with '+' Crosshair above finger
            val finger = activeFingerNorm
            if (finger != null) {
                val loupeR = 54.dp.toPx()
                val rawCx = finger.x * w
                val loupeCy = (finger.y * h - loupeR - 46.dp.toPx()).coerceAtLeast(loupeR + 8.dp.toPx())
                val loupeCx = rawCx.coerceIn(loupeR + 8.dp.toPx(), (w - loupeR - 8.dp.toPx()).coerceAtLeast(loupeR + 8.dp.toPx()))
                val loupeCenter = Offset(loupeCx, loupeCy)

                val circlePath = Path().apply {
                    addOval(
                        androidx.compose.ui.geometry.Rect(
                            left = loupeCx - loupeR,
                            top = loupeCy - loupeR,
                            right = loupeCx + loupeR,
                            bottom = loupeCy + loupeR
                        )
                    )
                }
                val zoom = 3f
                val srcHalfW = (bitmap.width / zoom) * (loupeR / w.coerceAtLeast(1f))
                val srcHalfH = (bitmap.height / zoom) * (loupeR / h.coerceAtLeast(1f))
                val srcLeft = (finger.x * bitmap.width - srcHalfW).roundToInt()
                    .coerceIn(0, (bitmap.width - 2).coerceAtLeast(0))
                val srcTop = (finger.y * bitmap.height - srcHalfH).roundToInt()
                    .coerceIn(0, (bitmap.height - 2).coerceAtLeast(0))
                val srcW = (srcHalfW * 2f).roundToInt().coerceIn(1, (bitmap.width - srcLeft).coerceAtLeast(1))
                val srcH = (srcHalfH * 2f).roundToInt().coerceIn(1, (bitmap.height - srcTop).coerceAtLeast(1))

                clipPath(circlePath) {
                    drawRect(Color.Black, Offset(loupeCx - loupeR, loupeCy - loupeR), androidx.compose.ui.geometry.Size(loupeR * 2, loupeR * 2))
                    drawImage(
                        image = imageBitmap,
                        srcOffset = IntOffset(srcLeft, srcTop),
                        srcSize = IntSize(srcW, srcH),
                        dstOffset = IntOffset((loupeCx - loupeR).roundToInt(), (loupeCy - loupeR).roundToInt()),
                        dstSize = IntSize((loupeR * 2).roundToInt(), (loupeR * 2).roundToInt())
                    )
                    // Sub-pixel '+' crosshair
                    drawLine(Color(0xFFFFE066), Offset(loupeCx - 16.dp.toPx(), loupeCy), Offset(loupeCx + 16.dp.toPx(), loupeCy), 1.6.dp.toPx())
                    drawLine(Color(0xFFFFE066), Offset(loupeCx, loupeCy - 16.dp.toPx()), Offset(loupeCx, loupeCy + 16.dp.toPx()), 1.6.dp.toPx())
                    drawCircle(Color(0xFFEF4444), radius = 2.5.dp.toPx(), center = loupeCenter)
                }
                drawCircle(color = HeaderRoyalGold, radius = loupeR, center = loupeCenter, style = Stroke(3.dp.toPx()))
                drawCircle(color = HeaderDeepGreen, radius = loupeR + 2.dp.toPx(), center = loupeCenter, style = Stroke(1.5.dp.toPx()))
                drawContext.canvas.nativeCanvas.drawText(
                    "3× ZOOM",
                    loupeCx,
                    loupeCy + loupeR - 10.dp.toPx(),
                    android.graphics.Paint().apply {
                        isAntiAlias = true
                        textAlign = android.graphics.Paint.Align.CENTER
                        textSize = 9.5.sp.toPx()
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                        color = android.graphics.Color.rgb(255, 224, 102)
                        setShadowLayer(3f, 0f, 1f, android.graphics.Color.BLACK)
                    }
                )
            }
        }
    }
}

/**
 * AI Count photo canvas with numbered dot overlay (1, 2, 3...)
 * One-tap correction: tap empty area = +1 dot, tap existing dot = -1 dot.
 */
@Composable
fun AiCountDotOverlayCanvas(
    bitmap: Bitmap,
    items: List<CountedDotItem>,
    onAddDot: (nx: Float, ny: Float) -> Unit,
    onRemoveDot: (index: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    val currentItems by rememberUpdatedState(items)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio((bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()).coerceIn(0.65f, 1.85f))
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0F172A))
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val w = canvasSize.width.coerceAtLeast(1).toFloat()
                    val h = canvasSize.height.coerceAtLeast(1).toFloat()
                    val nx = (offset.x / w).coerceIn(0.02f, 0.98f)
                    val ny = (offset.y / h).coerceIn(0.02f, 0.98f)
                    // Hit-test existing dots for -1 removal
                    val hitIdx = currentItems.indexOfFirst { dot ->
                        val dx = dot.x * w - offset.x
                        val dy = dot.y * h - offset.y
                        hypot(dx, dy) <= 46f
                    }
                    if (hitIdx >= 0) {
                        onRemoveDot(hitIdx)
                    } else {
                        onAddDot(nx, ny)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(w.roundToInt(), h.roundToInt())
            )
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = 10.5.sp.toPx()
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                color = android.graphics.Color.WHITE
            }
            items.forEachIndexed { idx, dot ->
                val cx = dot.x * w
                val cy = dot.y * h
                drawCircle(color = HeaderDeepGreen.copy(alpha = 0.92f), radius = 11.dp.toPx(), center = Offset(cx, cy))
                drawCircle(color = HeaderRoyalGold, radius = 11.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.8.dp.toPx()))
                drawContext.canvas.nativeCanvas.drawText("${idx + 1}", cx, cy + 3.8.dp.toPx(), paint)
            }
        }
    }
}
