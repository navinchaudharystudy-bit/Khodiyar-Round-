package com.example.ui.lion

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.ForestDeepGreen
import com.example.ui.theme.ForestLeafGreen
import com.example.ui.theme.GirnarLionGoldSoft
import com.example.util.LionImageEditorHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LionImageEnhanceCropDialog(
    sourcePath: String,
    title: String = "ફોટો ક્રોપ અને નાઇટ એન્હાન્સ",
    onDismiss: () -> Unit,
    onApplied: (editedPath: String, brightness: Float, contrast: Float) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember(sourcePath) { mutableStateOf<Bitmap?>(null) }
    var isProcessing by remember { mutableStateOf(false) }

    // Normalized crop box [0f..1f]
    var cropLeft by remember { mutableFloatStateOf(0.05f) }
    var cropTop by remember { mutableFloatStateOf(0.05f) }
    var cropRight by remember { mutableFloatStateOf(0.95f) }
    var cropBottom by remember { mutableFloatStateOf(0.95f) }

    var brightness by remember { mutableFloatStateOf(0f) } // -80..100
    var contrast by remember { mutableFloatStateOf(1f) }   // 0.6..2.0
    var showGrid by remember { mutableStateOf(true) }

    LaunchedEffect(sourcePath) {
        sourceBitmap = withContext(Dispatchers.IO) {
            LionImageEditorHelper.decodeScaledBitmapFromFile(sourcePath, maxDim = 1280)
        }
    }

    val previewFilter = remember(brightness, contrast) {
        val c = contrast.coerceIn(0.5f, 2.2f)
        val b = brightness.coerceIn(-100f, 120f)
        val t = (-0.5f * c + 0.5f) * 255f + b
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(8.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = ForestDeepGreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                title,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "ચહેરો/કાન ઝૂમ-ક્રોપ અને ઓછી લાઈટ એન્હાન્સમેન્ટ",
                                style = MaterialTheme.typography.labelSmall,
                                color = GirnarLionGoldSoft
                            )
                        }
                        IconButton(onClick = { showGrid = !showGrid }) {
                            Icon(
                                if (showGrid) Icons.Filled.GridOn else Icons.Filled.GridOff,
                                contentDescription = "ગ્રીડ ચાલુ/બંધ",
                                tint = if (showGrid) GirnarLionGoldSoft else Color.White
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Interactive Crop Canvas
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(310.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = sourceBitmap
                        if (bmp == null) {
                            CircularProgressIndicator(color = GirnarLionGoldSoft)
                        } else {
                            val imgBmp = remember(bmp) { bmp.asImageBitmap() }
                            Image(
                                bitmap = imgBmp,
                                contentDescription = "ક્રોપ પ્રિવ્યુ",
                                colorFilter = previewFilter,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            val w = size.width.toFloat().coerceAtLeast(1f)
                                            val h = size.height.toFloat().coerceAtLeast(1f)
                                            val xNorm = (change.position.x / w).coerceIn(0f, 1f)
                                            val yNorm = (change.position.y / h).coerceIn(0f, 1f)
                                            val dx = dragAmount.x / w
                                            val dy = dragAmount.y / h

                                            val midX = (cropLeft + cropRight) / 2f
                                            val midY = (cropTop + cropBottom) / 2f
                                            val edgeThreshold = 0.14f

                                            when {
                                                kotlin.math.abs(xNorm - cropLeft) < edgeThreshold ->
                                                    cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - 0.15f)
                                                kotlin.math.abs(xNorm - cropRight) < edgeThreshold ->
                                                    cropRight = (cropRight + dx).coerceIn(cropLeft + 0.15f, 1f)
                                                kotlin.math.abs(yNorm - cropTop) < edgeThreshold ->
                                                    cropTop = (cropTop + dy).coerceIn(0f, cropBottom - 0.15f)
                                                kotlin.math.abs(yNorm - cropBottom) < edgeThreshold ->
                                                    cropBottom = (cropBottom + dy).coerceIn(cropTop + 0.15f, 1f)
                                                xNorm in cropLeft..cropRight && yNorm in cropTop..cropBottom -> {
                                                    val cw = cropRight - cropLeft
                                                    val ch = cropBottom - cropTop
                                                    val nl = (cropLeft + dx).coerceIn(0f, 1f - cw)
                                                    val nt = (cropTop + dy).coerceIn(0f, 1f - ch)
                                                    cropLeft = nl
                                                    cropRight = nl + cw
                                                    cropTop = nt
                                                    cropBottom = nt + ch
                                                }
                                                else -> {
                                                    if (xNorm < midX) cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - 0.15f)
                                                    else cropRight = (cropRight + dx).coerceIn(cropLeft + 0.15f, 1f)
                                                    if (yNorm < midY) cropTop = (cropTop + dy).coerceIn(0f, cropBottom - 0.15f)
                                                    else cropBottom = (cropBottom + dy).coerceIn(cropTop + 0.15f, 1f)
                                                }
                                            }
                                        }
                                    }
                            ) {
                                val lx = cropLeft * size.width
                                val ty = cropTop * size.height
                                val rx = cropRight * size.width
                                val by = cropBottom * size.height

                                // Dim outside region
                                val dim = Color.Black.copy(alpha = 0.52f)
                                drawRect(dim, Offset(0f, 0f), Size(size.width, ty))
                                drawRect(dim, Offset(0f, by), Size(size.width, size.height - by))
                                drawRect(dim, Offset(0f, ty), Size(lx, by - ty))
                                drawRect(dim, Offset(rx, ty), Size(size.width - rx, by - ty))

                                // Crop border
                                drawRect(
                                    color = GirnarLionGoldSoft,
                                    topLeft = Offset(lx, ty),
                                    size = Size(rx - lx, by - ty),
                                    style = Stroke(width = 3.dp.toPx())
                                )

                                // Rule-of-thirds grid overlay
                                if (showGrid) {
                                    val thirdW = (rx - lx) / 3f
                                    val thirdH = (by - ty) / 3f
                                    for (i in 1..2) {
                                        drawLine(
                                            Color.White.copy(alpha = 0.55f),
                                            Offset(lx + thirdW * i, ty),
                                            Offset(lx + thirdW * i, by),
                                            strokeWidth = 1.dp.toPx()
                                        )
                                        drawLine(
                                            Color.White.copy(alpha = 0.55f),
                                            Offset(lx, ty + thirdH * i),
                                            Offset(rx, ty + thirdH * i),
                                            strokeWidth = 1.dp.toPx()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Preset chips for quick ear/face zoom & auto night enhance
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val bmp = sourceBitmap ?: return@FilledTonalButton
                                val (b, c) = LionImageEditorHelper.suggestAutoEnhancePreset(bmp)
                                brightness = b
                                contrast = c
                            },
                            modifier = Modifier.weight(1f).testTag("lion_auto_enhance_btn")
                        ) {
                            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ઓટો-એન્હાન્સ", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                cropLeft = 0.2f; cropTop = 0.15f; cropRight = 0.8f; cropBottom = 0.75f
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.CropFree, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ચહેરો/કાન ઝૂમ", maxLines = 1)
                        }
                    }

                    // Brightness Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("બ્રાઇટનેસ (Brightness)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text("${brightness.toInt()}", style = MaterialTheme.typography.labelLarge, color = ForestLeafGreen)
                        }
                        Slider(
                            value = brightness,
                            onValueChange = { brightness = it },
                            valueRange = -80f..100f
                        )
                    }

                    // Contrast Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("કોન્ટ્રાસ્ટ (Contrast)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(String.format("%.2fx", contrast), style = MaterialTheme.typography.labelLarge, color = ForestLeafGreen)
                        }
                        Slider(
                            value = contrast,
                            onValueChange = { contrast = it },
                            valueRange = 0.6f..2.0f
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                cropLeft = 0f; cropTop = 0f; cropRight = 1f; cropBottom = 1f
                                brightness = 0f; contrast = 1f
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("રીસેટ")
                        }
                        Button(
                            enabled = sourceBitmap != null && !isProcessing,
                            onClick = {
                                val bmp = sourceBitmap ?: return@Button
                                isProcessing = true
                                scope.launch {
                                    val savedPath = withContext(Dispatchers.IO) {
                                        val edited = LionImageEditorHelper.cropAndEnhanceBitmap(
                                            source = bmp,
                                            cropRect = RectF(cropLeft, cropTop, cropRight, cropBottom),
                                            brightness = brightness,
                                            contrast = contrast
                                        )
                                        val out = LionImageEditorHelper.saveBitmapCompressed(context, edited, prefix = "lion_enh_")
                                        if (edited !== bmp) edited.recycle()
                                        out
                                    }
                                    isProcessing = false
                                    if (!savedPath.isNullOrBlank()) {
                                        onApplied(savedPath, brightness, contrast)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1.4f).height(48.dp).testTag("lion_crop_apply_btn")
                        ) {
                            if (isProcessing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Filled.Check, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("એપ્લાય અને સેવ")
                            }
                        }
                    }
                }
            }
        }
    }
}
