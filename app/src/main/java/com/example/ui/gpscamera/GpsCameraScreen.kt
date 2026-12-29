package com.example.ui.gpscamera

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

@Composable
fun GpsCameraScreen(
    beatName: String,
    officerName: String,
    onBack: () -> Unit,
    onAttachEvidence: (GpsEvidenceItem, GpsAttachTarget) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    BackHandler(onBack = onBack)

    // Permissions state
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.containsKey(Manifest.permission.CAMERA)) {
            hasCameraPermission = result[Manifest.permission.CAMERA] == true
        }
        if (result.containsKey(Manifest.permission.ACCESS_FINE_LOCATION) || result.containsKey(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            hasLocationPermission = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        }
        if (result.containsKey(Manifest.permission.RECORD_AUDIO)) {
            hasAudioPermission = result[Manifest.permission.RECORD_AUDIO] == true
        }
    }

    LaunchedEffect(Unit) {
        val needed = mutableListOf<String>()
        if (!hasCameraPermission) needed.add(Manifest.permission.CAMERA)
        if (!hasLocationPermission) needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (needed.isNotEmpty()) {
            permLauncher.launch(needed.toTypedArray())
        }
    }

    // Settings & persisted gallery
    var settings by remember { mutableStateOf(GpsCameraStore.loadSettings(context, officerName)) }
    val effectiveBeat = remember(settings.beatNameOverride, beatName) {
        settings.beatNameOverride.ifBlank { beatName }.ifBlank { "ખોડિયાર રાઉન્ડ" }
    }
    var galleryItems by remember { mutableStateOf(GpsCameraStore.loadEvidenceList(context)) }

    // Camera controls state
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var captureMode by remember { mutableStateOf(GpsCaptureMode.PHOTO) }
    var flashMode by remember { mutableStateOf(GpsFlashMode.AUTO) }
    var timerOption by remember { mutableStateOf(GpsTimerOption.OFF) }
    var showGrid by remember { mutableStateOf(false) }
    var showLevel by remember { mutableStateOf(false) }
    var aeLocked by remember { mutableStateOf(false) }
    var nightMode by remember { mutableStateOf(false) }
    var selectedTag by remember { mutableStateOf(GpsCaseTag.PATROL) }
    var photoNote by remember { mutableStateOf("") }

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var showGalleryDialog by remember { mutableStateOf(false) }
    var lastCapturedPreview by remember { mutableStateOf<GpsEvidenceItem?>(null) }

    // Live CameraX bindings
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCaptureRef by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var minZoom by remember { mutableFloatStateOf(1f) }
    var hardwareMaxZoom by remember { mutableFloatStateOf(5f) }
    val unlimitedMaxZoom = remember(hardwareMaxZoom) { maxOf(hardwareMaxZoom, 100f) }
    var evDisplay by remember { mutableFloatStateOf(0f) }
    var evIndex by remember { mutableIntStateOf(0) }
    var evMin by remember { mutableIntStateOf(-4) }
    var evMax by remember { mutableIntStateOf(4) }
    var evStep by remember { mutableFloatStateOf(0.5f) }
    var resolutionLabel by remember { mutableStateOf("8K MAX") }
    var isCapturing by remember { mutableStateOf(false) }
    var countdownSec by remember { mutableIntStateOf(0) }

    // Live date/time + available storage
    var liveDateTime by remember { mutableStateOf(GpsCameraStore.formatDateTimeDisplay()) }
    var storageGb by remember { mutableStateOf(GpsCameraStore.availableStorageGb(context)) }
    LaunchedEffect(Unit) {
        var tick = 0
        while (true) {
            liveDateTime = GpsCameraStore.formatDateTimeDisplay()
            if (tick % 10 == 0) {
                storageGb = GpsCameraStore.availableStorageGb(context)
            }
            if (activeRecording != null) {
                recordingSeconds++
            }
            tick++
            delay(1000L)
        }
    }

    // Live GPS + Orientation
    var liveGps by remember { mutableStateOf(GpsCameraFix()) }
    var lockedGps by remember { mutableStateOf<GpsCameraFix?>(null) }
    val activeGps = lockedGps ?: liveGps

    LaunchedEffect(hasLocationPermission) {
        if (!hasLocationPermission) return@LaunchedEffect
        GpsCameraSensorEngine.highAccuracyGpsFlow(context).collect { fix ->
            liveGps = fix
        }
    }

    var orientation by remember { mutableStateOf(GpsOrientationState()) }
    LaunchedEffect(Unit) {
        GpsCameraSensorEngine.orientationFlow(context).collect { state ->
            orientation = state
        }
    }

    // Sync flash / torch / night mode to CameraX
    LaunchedEffect(cameraRef, imageCaptureRef, flashMode, nightMode) {
        val cam = cameraRef ?: return@LaunchedEffect
        val ic = imageCaptureRef
        val torchOn = nightMode || flashMode == GpsFlashMode.TORCH
        if (cam.cameraInfo.hasFlashUnit()) {
            cam.cameraControl.enableTorch(torchOn)
        }
        ic?.flashMode = when {
            torchOn || flashMode == GpsFlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
            flashMode == GpsFlashMode.ON -> ImageCapture.FLASH_MODE_ON
            else -> ImageCapture.FLASH_MODE_AUTO
        }
    }

    // Helper: capture single photo & bake official Canvas watermark
    fun takeSinglePhoto(isBurst: Boolean = false) {
        val ic = imageCaptureRef ?: run {
            onShowMessage("કેમેરા તૈયાર નથી.")
            return
        }
        if (isCapturing && !isBurst) return
        isCapturing = true
        GpsCameraWatermarkEngine.playShutterSound(settings.silentShutter)

        val tempFile = GpsCameraStore.createTempCaptureFile(context, "jpg")
        val outputOpts = ImageCapture.OutputFileOptions.Builder(tempFile).build()
        val captureFix = activeGps
        val captureOrientation = orientation
        val captureTag = selectedTag
        val captureNote = photoNote
        val captureTs = System.currentTimeMillis()
        val extraDigitalZoom = if (zoomRatio > hardwareMaxZoom && hardwareMaxZoom > 0f) {
            (zoomRatio / hardwareMaxZoom).coerceIn(1f, 25f)
        } else 1f

        ic.takePicture(
            outputOpts,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    scope.launch {
                        val saved = GpsCameraWatermarkEngine.bakeWatermarkedPhoto(
                            context = context,
                            rawFile = tempFile,
                            settings = settings,
                            fix = captureFix,
                            orientation = captureOrientation,
                            categoryTag = captureTag,
                            note = captureNote,
                            beatName = effectiveBeat,
                            timestampMs = captureTs,
                            extraDigitalZoom = extraDigitalZoom
                        )
                        isCapturing = false
                        if (saved != null) {
                            galleryItems = GpsCameraStore.loadEvidenceList(context)
                            if (isBurst) {
                                onShowMessage("બર્સ્ટ ફોટો સેવ થયો: ${saved.proofCode}")
                            } else {
                                lastCapturedPreview = saved
                            }
                        } else {
                            onShowMessage("વોટરમાર્ક ફોટો સેવ કરવામાં ભૂલ આવી.")
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    isCapturing = false
                    runCatching { tempFile.delete() }
                    onShowMessage("ફોટો લેવામાં ભૂલ: ${exception.localizedMessage ?: "ફરી પ્રયાસ કરો"}")
                }
            }
        )
    }

    fun triggerPhotoWithTimer() {
        if (timerOption == GpsTimerOption.OFF) {
            takeSinglePhoto()
        } else {
            scope.launch {
                for (s in timerOption.seconds downTo 1) {
                    countdownSec = s
                    delay(1000L)
                }
                countdownSec = 0
                takeSinglePhoto()
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun toggleVideoRecording() {
        val currentRec = activeRecording
        if (currentRec != null) {
            currentRec.stop()
            activeRecording = null
            recordingSeconds = 0
            return
        }
        val vc = videoCaptureRef ?: run {
            onShowMessage("વિડિઓ કેમેરા ઉપલબ્ધ નથી.")
            return
        }
        val outFile = GpsCameraStore.createTempCaptureFile(context, "mp4")
        val fileOutput = FileOutputOptions.Builder(outFile).build()
        val captureFix = activeGps
        val captureOrientation = orientation
        val captureTag = selectedTag
        val captureNote = photoNote
        val captureTs = System.currentTimeMillis()

        val pending = vc.output.prepareRecording(context, fileOutput).apply {
            if (hasAudioPermission) {
                withAudioEnabled()
            }
        }
        recordingSeconds = 0
        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            if (event is VideoRecordEvent.Finalize) {
                activeRecording = null
                recordingSeconds = 0
                if (!event.hasError()) {
                    scope.launch {
                        val saved = GpsCameraWatermarkEngine.registerVideoEvidence(
                            context = context,
                            videoFile = outFile,
                            settings = settings,
                            fix = captureFix,
                            orientation = captureOrientation,
                            categoryTag = captureTag,
                            note = captureNote,
                            beatName = effectiveBeat,
                            timestampMs = captureTs
                        )
                        if (saved != null) {
                            galleryItems = GpsCameraStore.loadEvidenceList(context)
                            lastCapturedPreview = saved
                        }
                    }
                } else {
                    runCatching { outFile.delete() }
                    onShowMessage("વિડિઓ રેકોર્ડિંગ નિષ્ફળ ગયું.")
                }
            }
        }
    }

    // Bind camera preview view
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(hasCameraPermission, lensFacing, captureMode) {
        if (!hasCameraPermission) {
            onDispose { }
        } else {
            val providerFuture = ProcessCameraProvider.getInstance(context)
            providerFuture.addListener({
                runCatching {
                    val provider = providerFuture.get()
                    provider.unbindAll()

                    val maxResSelector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(7680, 4320),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                        .build()

                    val preview = Preview.Builder()
                        .setResolutionSelector(maxResSelector)
                        .build()
                        .also { it.setSurfaceProvider(previewView.surfaceProvider) }

                    val ic = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .setJpegQuality(100)
                        .setResolutionSelector(maxResSelector)
                        .build()

                    val recorder = Recorder.Builder()
                        .setQualitySelector(
                            QualitySelector.from(
                                Quality.HIGHEST,
                                FallbackStrategy.higherQualityOrLowerThan(Quality.UHD)
                            )
                        )
                        .build()
                    val vc = VideoCapture.withOutput(recorder)

                    val selector = CameraSelector.Builder()
                        .requireLensFacing(lensFacing)
                        .build()

                    val cam = provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        ic,
                        vc
                    )
                    cameraRef = cam
                    imageCaptureRef = ic
                    videoCaptureRef = vc

                    val res = ic.resolutionInfo?.resolution
                    resolutionLabel = if (res != null) {
                        val mp = (res.width.toLong() * res.height.toLong()) / 1_000_000.0
                        if (res.width >= 7000 || res.height >= 7000) "8K UHD"
                        else String.format(Locale.US, "%.0fMP MAX", mp.coerceAtLeast(1.0))
                    } else "8K MAX"

                    val zs = cam.cameraInfo.zoomState.value
                    minZoom = zs?.minZoomRatio ?: 1f
                    hardwareMaxZoom = (zs?.maxZoomRatio ?: 5f).coerceAtLeast(1f)
                    zoomRatio = zs?.zoomRatio ?: 1f

                    val es = cam.cameraInfo.exposureState
                    if (es.isExposureCompensationSupported) {
                        evMin = es.exposureCompensationRange.lower
                        evMax = es.exposureCompensationRange.upper
                        evStep = es.exposureCompensationStep.toFloat().coerceAtLeast(0.1f)
                        evIndex = es.exposureCompensationIndex
                        evDisplay = (evIndex * evStep).coerceIn(-2f, 2f)
                    }
                }.onFailure {
                    onShowMessage("કેમેરા શરૂ કરવામાં ભૂલ: ${it.localizedMessage ?: "ઉપકરણ તપાસો"}")
                }
            }, ContextCompat.getMainExecutor(context))

            onDispose {
                runCatching { activeRecording?.stop() }
                activeRecording = null
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!hasCameraPermission) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Filled.PhotoCamera,
                    contentDescription = null,
                    tint = HeroPillGoldBg,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "GPS કેમેરા માટે કેમેરા અને લોકેશન પરવાનગી જરૂરી છે",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        permLauncher.launch(
                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeroPillGoldBg, contentColor = HeaderDeepGreen),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("પરવાનગી આપો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onBack) {
                    Text("પાછા જાઓ", fontFamily = GujaratiFontFamily, color = Color.White)
                }
            }
        } else {
            // Helper for applying optical + seamless digital unlimited zoom
            val applyZoom: (Float) -> Unit = { desired ->
                val clamped = desired.coerceIn(minZoom, unlimitedMaxZoom)
                zoomRatio = clamped
                val hwTarget = clamped.coerceAtMost(hardwareMaxZoom)
                runCatching { cameraRef?.cameraControl?.setZoomRatio(hwTarget) }
            }
            val extraPreviewScale = if (zoomRatio > hardwareMaxZoom && hardwareMaxZoom > 0f) {
                (zoomRatio / hardwareMaxZoom).coerceIn(1f, 25f)
            } else 1f

            // Live CameraX Preview with tap-to-focus & pinch-to-zoom synced to slider
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .pointerInput(cameraRef, minZoom, unlimitedMaxZoom) {
                        detectTransformGestures { _, _, gestureZoom, _ ->
                            if (gestureZoom != 1f) {
                                applyZoom(zoomRatio * gestureZoom)
                            }
                        }
                    }
                    .pointerInput(cameraRef) {
                        detectTapGestures { offset ->
                            val cam = cameraRef ?: return@detectTapGestures
                            val factory = previewView.meteringPointFactory
                            val pt = factory.createPoint(offset.x, offset.y)
                            val action = FocusMeteringAction.Builder(pt, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            runCatching { cam.cameraControl.startFocusAndMetering(action) }
                        }
                    }
            ) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = extraPreviewScale
                            scaleY = extraPreviewScale
                        }
                )
            }

            // Grid & Auto-Level Bubble overlays
            if (showGrid) {
                RuleOfThirdsGridOverlay()
            }
            if (showLevel) {
                AutoLevelBubbleOverlay(orientation = orientation)
            }

            // Countdown Overlay
            if (countdownSec > 0) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = HeaderDeepGreen.copy(alpha = 0.85f),
                        shape = CircleShape,
                        border = BorderStroke(2.dp, HeroPillGoldBg)
                    ) {
                        Text(
                            text = countdownSec.toString(),
                            style = TextStyle(
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 54.sp,
                                fontWeight = FontWeight.Bold,
                                color = HeroPillGoldBg,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.padding(horizontal = 30.dp, vertical = 14.dp)
                        )
                    }
                }
            }

            // Top Bar + Live Telemetry HUD
            Column(modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
                GpsCameraTopBar(
                    hasNote = photoNote.isNotBlank(),
                    nightMode = nightMode,
                    gpsLocked = activeGps.isLocked,
                    showLevel = showLevel,
                    aeLocked = aeLocked,
                    showGrid = showGrid,
                    timer = timerOption,
                    onBack = onBack,
                    onToggleNightMode = {
                        nightMode = !nightMode
                        val targetEv = if (nightMode) 1.0f else 0f
                        evDisplay = targetEv
                        val idx = if (evStep > 0f) kotlin.math.round(targetEv / evStep).toInt().coerceIn(evMin, evMax) else 0
                        evIndex = idx
                        runCatching { cameraRef?.cameraControl?.setExposureCompensationIndex(idx) }
                        onShowMessage(if (nightMode) "નાઈટ મોડ ચાલુ (ટોર્ચ + EV બૂસ્ટ)" else "નાઈટ મોડ બંધ")
                    },
                    onToggleGpsLock = {
                        if (lockedGps != null) {
                            lockedGps = null
                            onShowMessage("GPS અનલોક — લાઈવ સેટેલાઈટ ચાલુ")
                        } else if (liveGps.hasFix) {
                            lockedGps = liveGps.copy(isLocked = true)
                            onShowMessage("GPS કોઓર્ડિનેટ લોક થયા ✓")
                        } else {
                            onShowMessage("હજી સેટેલાઈટ GPS સિગ્નલ મળ્યું નથી.")
                        }
                    },
                    onOpenNote = { showNoteDialog = true },
                    onToggleLevel = { showLevel = !showLevel },
                    onToggleAeLock = {
                        aeLocked = !aeLocked
                        val cam = cameraRef
                        if (cam != null) {
                            val pt = previewView.meteringPointFactory.createPoint(
                                previewView.width / 2f,
                                previewView.height / 2f
                            )
                            if (aeLocked) {
                                val action = FocusMeteringAction.Builder(pt, FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB)
                                    .disableAutoCancel()
                                    .build()
                                runCatching { cam.cameraControl.startFocusAndMetering(action) }
                            } else {
                                runCatching { cam.cameraControl.cancelFocusAndMetering() }
                            }
                        }
                        onShowMessage(if (aeLocked) "AE/WB લોક સક્રિય" else "AE/WB ઓટો મોડ")
                    },
                    onToggleGrid = { showGrid = !showGrid },
                    onCycleTimer = { timerOption = timerOption.next() },
                    onOpenSettings = { showSettingsDialog = true }
                )

                GpsLiveTelemetryHud(
                    liveDateTime = liveDateTime,
                    storageGb = storageGb,
                    gpsFix = activeGps,
                    orientation = orientation,
                    decimalPlaces = settings.decimalPlaces,
                    beatName = effectiveBeat,
                    activeNote = photoNote,
                    resolutionLabel = resolutionLabel
                )

                if (activeRecording != null) {
                    Surface(
                        color = Color(0xFFDC2626),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp)
                    ) {
                        Text(
                            text = String.format(Locale.US, "● REC  %02d:%02d", recordingSeconds / 60, recordingSeconds % 60),
                            style = TextStyle(
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontFeatureSettings = "tnum"
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Symmetric Left ZOOM Box (56.dp x 256.dp)
            LeftZoomControlRail(
                zoomRatio = zoomRatio,
                minZoom = minZoom,
                maxZoom = unlimitedMaxZoom,
                onZoomSelected = applyZoom,
                modifier = Modifier.align(Alignment.CenterStart)
            )

            // Symmetric Right BRIGHTNESS / EV Box (56.dp x 256.dp)
            RightExposureControlRail(
                evDisplayValue = evDisplay,
                onEvDisplayChange = { newEv ->
                    val clamped = newEv.coerceIn(-2f, 2f)
                    evDisplay = clamped
                    if (evMax > evMin && evStep > 0f) {
                        val idx = kotlin.math.round(clamped / evStep).toInt().coerceIn(evMin, evMax)
                        evIndex = idx
                        runCatching { cameraRef?.cameraControl?.setExposureCompensationIndex(idx) }
                    }
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            )

            // Bottom Control Dock (category row removed; safe-area padded above Android nav bar)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.68f))
                    .navigationBarsPadding()
                    .padding(top = 10.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // UPPERCASE English Mode Toggle: PHOTO • VIDEO
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GpsCaptureMode.entries.forEach { mode ->
                        val selected = captureMode == mode
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (activeRecording == null) {
                                        captureMode = mode
                                        if (mode == GpsCaptureMode.VIDEO && !hasAudioPermission) {
                                            permLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                        }
                                    }
                                }
                                .padding(horizontal = 20.dp, vertical = 4.dp)
                                .testTag("gps_mode_${mode.name.lowercase(Locale.US)}")
                        ) {
                            Text(
                                text = mode.labelGu,
                                style = TextStyle(
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontSize = 13.sp,
                                    letterSpacing = 1.2.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (selected) HeroPillGoldBg else Color.White.copy(alpha = 0.68f)
                                )
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (selected) 26.dp else 0.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (selected) HeaderRoyalGold else Color.Transparent)
                            )
                        }
                    }
                }

                // Shutter Bar: Flash Auto (left) | Gold-Ring Shutter (center) | Rotate & Gallery (right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Left: Flash Auto Button
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Surface(
                            color = Color.White.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { flashMode = flashMode.next() }
                                .testTag("gps_camera_flash_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = when (flashMode) {
                                        GpsFlashMode.AUTO -> Icons.Filled.FlashAuto
                                        GpsFlashMode.ON -> Icons.Filled.FlashOn
                                        GpsFlashMode.OFF -> Icons.Filled.FlashOff
                                        GpsFlashMode.TORCH -> Icons.Filled.Highlight
                                    },
                                    contentDescription = "ફ્લેશ: ${flashMode.labelGu}",
                                    tint = if (flashMode == GpsFlashMode.OFF) Color.White.copy(alpha = 0.65f) else HeroPillGoldBg,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = flashMode.labelGu,
                                    style = TextStyle(
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                )
                            }
                        }
                    }

                    // Center: Large Gold-Ring White Shutter Button
                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .clip(CircleShape)
                            .border(4.dp, HeaderRoyalGold, CircleShape)
                            .padding(5.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    activeRecording != null -> Color(0xFFDC2626)
                                    captureMode == GpsCaptureMode.VIDEO -> Color(0xFFEF4444)
                                    else -> Color.White
                                }
                            )
                            .clickable(enabled = !isCapturing) {
                                if (captureMode == GpsCaptureMode.VIDEO) toggleVideoRecording()
                                else triggerPhotoWithTimer()
                            }
                            .testTag("gps_camera_shutter_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isCapturing) {
                            CircularProgressIndicator(
                                color = HeaderDeepGreen,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(26.dp)
                            )
                        } else if (activeRecording != null) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.White)
                            )
                        }
                    }

                    // Right: Camera Rotate + Gallery Thumbnail
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                    ) {
                        IconButton(
                            onClick = {
                                if (activeRecording == null) {
                                    lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                        CameraSelector.LENS_FACING_FRONT
                                    } else {
                                        CameraSelector.LENS_FACING_BACK
                                    }
                                }
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .testTag("gps_camera_flip_btn")
                        ) {
                            Icon(
                                Icons.Filled.FlipCameraAndroid,
                                contentDescription = "કેમેરા બદલો",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.5.dp, HeaderRoyalGold.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                                .background(HeaderDeepGreen)
                                .clickable { showGalleryDialog = true }
                                .testTag("gps_camera_gallery_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            val latest = galleryItems.firstOrNull()
                            if (latest != null && File(latest.thumbnailPath.ifBlank { latest.filePath }).exists()) {
                                AsyncImage(
                                    model = File(latest.thumbnailPath.ifBlank { latest.filePath }),
                                    contentDescription = "GPS પુરાવા ગેલેરી",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    Icons.Filled.PhotoLibrary,
                                    contentDescription = "ગેલેરી",
                                    tint = HeroPillGoldBg,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            if (galleryItems.isNotEmpty()) {
                                Surface(
                                    color = HeaderDeepGreen.copy(alpha = 0.9f),
                                    shape = RoundedCornerShape(topStart = 6.dp),
                                    modifier = Modifier.align(Alignment.BottomEnd)
                                ) {
                                    Text(
                                        text = galleryItems.size.toString(),
                                        style = TextStyle(
                                            fontFamily = HeaderEnglishSansFamily,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = HeroPillGoldBg,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialogs
    if (showSettingsDialog) {
        GpsCameraSettingsDialog(
            initialSettings = settings,
            defaultBeatName = beatName.ifBlank { "ખોડિયાર રાઉન્ડ" },
            onSave = { updated ->
                settings = updated
                GpsCameraStore.saveSettings(context, updated)
                onShowMessage("વોટરમાર્ક સેટિંગ્સ સાચવાયા ✓")
            },
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showNoteDialog) {
        GpsCameraQuickNoteDialog(
            initialNote = photoNote,
            onSave = { photoNote = it },
            onDismiss = { showNoteDialog = false }
        )
    }

    lastCapturedPreview?.let { item ->
        GpsPostCaptureDialog(
            item = item,
            decimalPlaces = settings.decimalPlaces,
            onAttach = { ev, target ->
                onAttachEvidence(ev, target)
                galleryItems = GpsCameraStore.markEvidenceAttached(context, ev.id, target.labelGu)
                lastCapturedPreview = null
            },
            onShareWhatsApp = { ev ->
                GpsCameraStore.shareToWhatsAppOrChooser(context, ev, settings.decimalPlaces, preferWhatsApp = true)
            },
            onExportGallery = { ev ->
                val ok = GpsCameraStore.exportCopyToGallery(context, ev)
                onShowMessage(if (ok) "ઓફલાઈન અને ગેલેરીમાં સેવ થયું ✓" else "ઓફલાઈન એપ સ્ટોરેજમાં સેવ થયું ✓")
            },
            onKeepOfflineAndClose = { lastCapturedPreview = null }
        )
    }

    if (showGalleryDialog) {
        GpsCameraGalleryDialog(
            items = galleryItems,
            beatName = effectiveBeat,
            officerName = settings.officerName,
            decimalPlaces = settings.decimalPlaces,
            onAttach = { ev, target ->
                onAttachEvidence(ev, target)
                galleryItems = GpsCameraStore.markEvidenceAttached(context, ev.id, target.labelGu)
            },
            onDelete = { ev ->
                galleryItems = GpsCameraStore.deleteEvidenceItem(context, ev)
                onShowMessage("પુરાવો કાઢી નાખવામાં આવ્યો.")
            },
            onShowMessage = onShowMessage,
            onDismiss = { showGalleryDialog = false }
        )
    }
}
