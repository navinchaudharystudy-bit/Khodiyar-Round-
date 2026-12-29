package com.example.ui.wildlife

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.FloraFieldObservationEntity
import com.example.data.local.FloraPhotoEntity
import com.example.data.model.FloraKeyNormalizer
import com.example.data.model.FloraPhotoCategory
import com.example.data.model.FloraPhotoSourceType
import com.example.data.model.ForestCatalogs
import com.example.data.preferences.OfficerSession
import com.example.ui.components.GujaratiDropdown
import com.example.ui.components.GujaratiVoiceTextField
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.components.safeModalBackdropPadding
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.LocationHelper
import com.example.util.PhotoWatermarkHelper
import com.example.util.PhotoWatermarkMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
internal fun FloraPhotoGallerySection(
    treeId: String,
    photos: List<FloraPhotoEntity>,
    session: OfficerSession,
    onAddPhoto: (FloraPhotoEntity) -> Unit,
    onDeletePhoto: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    var selectedSourceTab by remember { mutableStateOf(FloraPhotoSourceType.OFFICIAL_FIELD) }
    var selectedCategoryFilter by remember { mutableStateOf<FloraPhotoCategory?>(null) }
    var showAddPhotoDialog by remember { mutableStateOf(false) }
    var fullScreenPhoto by remember { mutableStateOf<FloraPhotoEntity?>(null) }

    val filtered = remember(photos, selectedSourceTab, selectedCategoryFilter) {
        photos.filter { ph ->
            ph.photoSourceType == selectedSourceTab.code &&
                (selectedCategoryFilter == null || ph.photoCategory == selectedCategoryFilter?.code)
        }
    }

    val officialCount = remember(photos) { photos.count { it.photoSourceType == FloraPhotoSourceType.OFFICIAL_FIELD.code } }
    val refCount = remember(photos) { photos.count { it.photoSourceType == FloraPhotoSourceType.REFERENCE.code } }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Strict Separation: Official Field Photos vs Reference Photos
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = if (selectedSourceTab == FloraPhotoSourceType.OFFICIAL_FIELD) HrmsOfficialGreen else Color.White,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HrmsOfficialGreen),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clickable { selectedSourceTab = FloraPhotoSourceType.OFFICIAL_FIELD }
                    .testTag("flora_gallery_tab_official")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(
                        text = "ફિલ્ડ ફોટા ($officialCount)",
                        color = if (selectedSourceTab == FloraPhotoSourceType.OFFICIAL_FIELD) Color.White else HrmsOfficialGreen,
                        fontWeight = FontWeight.Bold,
                        fontFamily = GujaratiFontFamily,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Surface(
                color = if (selectedSourceTab == FloraPhotoSourceType.REFERENCE) HrmsExecGold else Color.White,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HrmsExecGold),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clickable { selectedSourceTab = FloraPhotoSourceType.REFERENCE }
                    .testTag("flora_gallery_tab_reference")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(
                        text = "સંદર્ભ ફોટા ($refCount)",
                        color = if (selectedSourceTab == FloraPhotoSourceType.REFERENCE) Color.White else Color(0xFF7A5A10),
                        fontWeight = FontWeight.Bold,
                        fontFamily = GujaratiFontFamily,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        Surface(
            color = if (selectedSourceTab == FloraPhotoSourceType.OFFICIAL_FIELD) Color(0xFFEAF5EE) else Color(0xFFFEF9E7),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (selectedSourceTab == FloraPhotoSourceType.OFFICIAL_FIELD) {
                    "અધિકૃત ફિલ્ડ ફોટા: વનકર્મચારી દ્વારા સ્થળ પર GPS અને તારીખ સાથે લીધેલા ફોટા."
                } else {
                    "સંદર્ભ (Reference) ફોટા: વૈજ્ઞાનિક સ્ત્રોત માટેના ફોટા. આને ક્યારેય Field Observation ગણવામાં આવતા નથી."
                },
                style = MaterialTheme.typography.labelSmall,
                fontFamily = GujaratiFontFamily,
                color = if (selectedSourceTab == FloraPhotoSourceType.OFFICIAL_FIELD) ForestDeepGreen else Color(0xFF6B4C00),
                modifier = Modifier.padding(10.dp)
            )
        }

        // 12-Category filter row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedCategoryFilter == null,
                onClick = { selectedCategoryFilter = null },
                label = { Text("બધા (12)", fontFamily = GujaratiFontFamily, style = MaterialTheme.typography.labelSmall) }
            )
            FloraPhotoCategory.entries.forEach { cat ->
                val c = photos.count { it.photoSourceType == selectedSourceTab.code && it.photoCategory == cat.code }
                FilterChip(
                    selected = selectedCategoryFilter == cat,
                    onClick = { selectedCategoryFilter = cat },
                    label = {
                        Text(
                            text = if (c > 0) "${cat.englishTitle} ($c)" else cat.englishTitle,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                )
            }
        }

        Button(
            onClick = { showAddPhotoDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen, contentColor = Color.White),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("flora_add_photo_btn")
        ) {
            Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("નવો ફોટો ઉમેરો (Camera / Gallery)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
        }

        if (filtered.isEmpty()) {
            Surface(color = HrmsExecBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "આ વિભાગમાં હજુ સુધી કોઈ ફોટો ઉપલબ્ધ નથી.",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = GujaratiFontFamily,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            filtered.forEach { ph ->
                val cat = FloraPhotoCategory.safeFromCode(ph.photoCategory)
                val isRef = ph.photoSourceType == FloraPhotoSourceType.REFERENCE.code
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (isRef) HrmsExecGold.copy(alpha = 0.6f) else HrmsOfficialGreen.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AsyncImage(
                            model = if (ph.imagePath.startsWith("https://", ignoreCase = true)) ph.imagePath else File(ph.imagePath),
                            contentDescription = "${cat.gujaratiTitle} - ${ph.description}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { fullScreenPhoto = ph }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${cat.gujaratiTitle} (${cat.englishTitle})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                fontFamily = GujaratiFontFamily,
                                color = ForestDeepGreen,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = if (isRef) Color(0xFFFEF3C7) else Color(0xFFDCFCE7),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = if (isRef) "Reference" else "Official Field",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isRef) Color(0xFF92400E) else ForestDeepGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (ph.description.isNotBlank()) {
                            Text(ph.description, style = MaterialTheme.typography.bodySmall, fontFamily = GujaratiFontFamily)
                        }
                        val gpsText = if (ph.latitude != 0.0 || ph.longitude != 0.0) {
                            String.format(Locale.US, " • GPS: %.5f, %.5f", ph.latitude, ph.longitude)
                        } else ""
                        Text(
                            text = "અપલોડ: ${ph.uploaderName.ifBlank { "-" }} • ${ph.capturedDate.ifBlank { "-" }}$gpsText",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF475569)
                        )
                        if (ph.sourceCredit.isNotBlank()) {
                            Text("સ્ત્રોત: ${ph.sourceCredit}", style = MaterialTheme.typography.labelSmall, color = EarthBarkBrown)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = { fullScreenPhoto = ph }) {
                                Icon(Icons.Filled.ZoomIn, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ફુલ સ્ક્રીન", fontFamily = GujaratiFontFamily)
                            }
                            if (session.role.canManageStaff || (session.displayName.isNotBlank() && ph.uploaderName == session.displayName)) {
                                TextButton(onClick = { onDeletePhoto(ph.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = HeaderSosRed)
                                    Spacer(Modifier.width(4.dp))
                                    Text("કાઢો", color = HeaderSosRed, fontFamily = GujaratiFontFamily)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPhotoDialog) {
        FloraAddPhotoDialog(
            treeId = treeId,
            session = session,
            defaultSourceType = selectedSourceTab,
            onDismiss = { showAddPhotoDialog = false },
            onSave = { entity ->
                onAddPhoto(entity)
                selectedSourceTab = FloraPhotoSourceType.safeFromCode(entity.photoSourceType)
                showAddPhotoDialog = false
            },
            onShowMessage = onShowMessage
        )
    }

    fullScreenPhoto?.let { ph ->
        FullScreenZoomPhotoDialog(photo = ph, onDismiss = { fullScreenPhoto = null })
    }
}

@Composable
private fun FullScreenZoomPhotoDialog(photo: FloraPhotoEntity, onDismiss: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val cat = FloraPhotoCategory.safeFromCode(photo.photoCategory)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .safeDrawingPadding()
        ) {
            AsyncImage(
                model = if (photo.imagePath.startsWith("https://", ignoreCase = true)) photo.imagePath else File(photo.imagePath),
                contentDescription = cat.gujaratiTitle,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            if (newScale > 1f) {
                                offsetX += pan.x
                                offsetY += pan.y
                            } else {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(cat.gujaratiTitle, color = Color.White, fontWeight = FontWeight.Bold, fontFamily = GujaratiFontFamily)
                    Text(
                        text = if (photo.photoSourceType == FloraPhotoSourceType.REFERENCE.code) "સંદર્ભ (Reference) ફોટો" else "અધિકૃત ફિલ્ડ ફોટો",
                        color = HeroPillGoldBg,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = GujaratiFontFamily
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun FloraAddPhotoDialog(
    treeId: String,
    session: OfficerSession,
    defaultSourceType: FloraPhotoSourceType,
    onDismiss: () -> Unit,
    onSave: (FloraPhotoEntity) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf(FloraPhotoCategory.FULL_TREE) }
    var sourceType by remember { mutableStateOf(defaultSourceType) }
    var description by remember { mutableStateOf("") }
    var sourceCredit by remember { mutableStateOf("") }
    var savedPath by remember { mutableStateOf("") }
    var lat by remember { mutableDoubleStateOf(0.0) }
    var lng by remember { mutableDoubleStateOf(0.0) }
    var pendingFile by remember { mutableStateOf<File?>(null) }

    suspend fun captureMeta(): PhotoWatermarkMeta {
        if (LocationHelper.hasLocationPermission(context)) {
            LocationHelper.getCurrentLocation(context)?.let { lat = it.latitude; lng = it.longitude }
        }
        return PhotoWatermarkMeta(
            date = DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso()),
            time = DateTimeHelper.currentTime(),
            latitude = lat,
            longitude = lng,
            beatName = session.assignedBeat,
            staffName = session.displayName
        )
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = pendingFile
        if (ok && f != null && f.exists()) {
            scope.launch {
                val meta = captureMeta()
                val stamped = withContext(Dispatchers.IO) {
                    if (sourceType == FloraPhotoSourceType.OFFICIAL_FIELD) {
                        PhotoWatermarkHelper.stampWatermarkOnExistingFile(context, f.absolutePath, meta)
                    } else f.absolutePath
                }
                if (stamped != null) savedPath = stamped
            }
        } else if (f != null && f.exists() && f.length() == 0L) {
            runCatching { f.delete() }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    if (sourceType == FloraPhotoSourceType.OFFICIAL_FIELD) {
                        val meta = captureMeta()
                        PhotoWatermarkHelper.saveWatermarkedPhotoFromUri(context, uri, meta)
                    } else {
                        PhotoWatermarkHelper.saveCleanPhotoFromUri(context, uri)
                    }
                }
                if (saved != null) savedPath = saved
                else onShowMessage("ફોટો લોડ કરવામાં ભૂલ આવી.")
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = SafeModalDialogProperties) {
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
                    .heightIn(max = 640.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.40f)),
                color = HrmsExecBg
            ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("નવો બોટનિકલ ફોટો ઉમેરો", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontFamily = GujaratiFontFamily, color = ForestDeepGreen)
                GujaratiDropdown(
                    label = "ફોટોનો પ્રકાર (12 વિભાગો)",
                    selectedValue = "${category.gujaratiTitle} (${category.englishTitle})",
                    options = FloraPhotoCategory.entries.map { "${it.gujaratiTitle} (${it.englishTitle})" },
                    onSelected = { chosen ->
                        category = FloraPhotoCategory.entries.firstOrNull { "${it.gujaratiTitle} (${it.englishTitle})" == chosen } ?: FloraPhotoCategory.FULL_TREE
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = sourceType == FloraPhotoSourceType.OFFICIAL_FIELD,
                        onClick = { sourceType = FloraPhotoSourceType.OFFICIAL_FIELD },
                        label = { Text("Official Field", fontFamily = GujaratiFontFamily) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = sourceType == FloraPhotoSourceType.REFERENCE,
                        onClick = { sourceType = FloraPhotoSourceType.REFERENCE },
                        label = { Text("Reference Photo", fontFamily = GujaratiFontFamily) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            runCatching {
                                val (file, uri) = PhotoWatermarkHelper.createCameraCaptureFile(context)
                                pendingFile = file
                                cameraLauncher.launch(uri)
                            }.onFailure { onShowMessage("કેમેરા ખોલવામાં ભૂલ આવી.") }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Camera", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        border = BorderStroke(1.dp, HrmsOfficialGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp), tint = HrmsOfficialGreen)
                        Spacer(Modifier.width(4.dp))
                        Text("Gallery", color = HrmsOfficialGreen, maxLines = 1)
                    }
                }
                if (savedPath.isNotBlank()) {
                    AsyncImage(
                        model = File(savedPath),
                        contentDescription = "પસંદ કરેલ ફોટો",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp))
                    )
                }
                GujaratiVoiceTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = "ફોટોનું વર્ણન (Description)",
                    onVoiceError = onShowMessage,
                    modifier = Modifier.fillMaxWidth()
                )
                if (sourceType == FloraPhotoSourceType.REFERENCE) {
                    OutlinedTextField(
                        value = sourceCredit,
                        onValueChange = { sourceCredit = it },
                        label = { Text("વૈજ્ઞાનિક સ્ત્રોત / Credit URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(12.dp)) {
                        Text("રદ કરો", fontFamily = GujaratiFontFamily)
                    }
                    Button(
                        onClick = {
                            if (savedPath.isBlank()) {
                                onShowMessage("કૃપા કરીને પહેલા Camera અથવા Gallery માંથી ફોટો લો.")
                                return@Button
                            }
                            onSave(
                                FloraPhotoEntity(
                                    id = "",
                                    ownerUid = "",
                                    treeId = treeId,
                                    photoCategory = category.code,
                                    photoSourceType = sourceType.code,
                                    imagePath = savedPath,
                                    description = description.trim(),
                                    uploaderName = session.displayName.ifBlank { session.role.badgeTitle },
                                    capturedDate = DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso()),
                                    latitude = lat,
                                    longitude = lng,
                                    sourceCredit = sourceCredit.trim()
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("સાચવો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        }
    }
}

@Composable
internal fun FloraObservationsSection(
    treeId: String,
    observations: List<FloraFieldObservationEntity>,
    session: OfficerSession,
    onAddObservation: (FloraFieldObservationEntity) -> Unit,
    onDeleteObservation: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = { showAddDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen, contentColor = Color.White),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("flora_add_obs_btn")
        ) {
            Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("+ નવું સ્થળ અવલોકન (GPS Field Observation)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
        }

        if (observations.isEmpty()) {
            Surface(color = HrmsExecBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "હજુ સુધી કોઈ વધારાનું ફિલ્ડ અવલોકન નોંધાયું નથી. અલગ અલગ સ્થળે જોવા મળતાં વૃક્ષોની GPS નોંધ અહીં અલગ સંગ્રહ થશે.",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = GujaratiFontFamily,
                    color = Color(0xFF64748B),
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            observations.forEach { obs ->
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HrmsOfficialGreen.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${obs.beat} • ${DateTimeHelper.formatDisplayDate(obs.date)} ${obs.time}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                fontFamily = GujaratiFontFamily,
                                color = ForestDeepGreen
                            )
                            Surface(color = Color(0xFFDCFCE7), shape = RoundedCornerShape(50)) {
                                Text(
                                    text = "સંખ્યા: ${obs.treeCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ForestDeepGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text("સ્થિતિ: ${obs.treeCondition} • ઊંચાઈ: ${obs.approxHeight.ifBlank { "-" }} • Girth: ${obs.girth.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall, fontFamily = GujaratiFontFamily)
                        val gps = if (obs.latitude != 0.0 || obs.longitude != 0.0) {
                            String.format(Locale.US, "%.5f, %.5f", obs.latitude, obs.longitude)
                        } else "નોંધાયેલ નથી"
                        Text("GPS: $gps • અવલોકનકાર: ${obs.observerName}", style = MaterialTheme.typography.labelSmall, color = StatusWaterBlue)
                        if (obs.locationDesc.isNotBlank()) Text("સ્થળ: ${obs.locationDesc}", style = MaterialTheme.typography.bodySmall, fontFamily = GujaratiFontFamily)
                        if (obs.remarks.isNotBlank()) Text("નોંધ: ${obs.remarks}", style = MaterialTheme.typography.bodySmall, fontFamily = GujaratiFontFamily)
                        if (obs.photoPath.isNotBlank()) {
                            AsyncImage(
                                model = File(obs.photoPath),
                                contentDescription = "Field Observation Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(10.dp))
                            )
                        }
                        if (session.role.canManageStaff) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { onDeleteObservation(obs.id) }) {
                                    Text("કાઢી નાખો", color = HeaderSosRed, fontFamily = GujaratiFontFamily)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        FloraAddObservationDialog(
            treeId = treeId,
            session = session,
            onDismiss = { showAddDialog = false },
            onSave = { entity ->
                onAddObservation(entity)
                showAddDialog = false
            },
            onShowMessage = onShowMessage
        )
    }
}

@Composable
private fun FloraAddObservationDialog(
    treeId: String,
    session: OfficerSession,
    onDismiss: () -> Unit,
    onSave: (FloraFieldObservationEntity) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var beat by remember {
        mutableStateOf(
            session.assignedBeat.takeIf { it in ForestCatalogs.beats } ?: ForestCatalogs.beats.first()
        )
    }
    var countText by remember { mutableStateOf("1") }
    var condition by remember { mutableStateOf(FloraKeyNormalizer.treeConditions.first()) }
    var height by remember { mutableStateOf("") }
    var girth by remember { mutableStateOf("") }
    var locationDesc by remember { mutableStateOf("") }
    var remarks by remember { mutableStateOf("") }
    var lat by remember { mutableDoubleStateOf(0.0) }
    var lng by remember { mutableDoubleStateOf(0.0) }
    var photoPath by remember { mutableStateOf("") }
    var pendingFile by remember { mutableStateOf<File?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = pendingFile
        if (ok && f != null && f.exists()) {
            scope.launch {
                val meta = PhotoWatermarkMeta(
                    date = DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso()),
                    time = DateTimeHelper.currentTime(),
                    latitude = lat,
                    longitude = lng,
                    beatName = beat,
                    staffName = session.displayName
                )
                val stamped = withContext(Dispatchers.IO) {
                    PhotoWatermarkHelper.stampWatermarkOnExistingFile(context, f.absolutePath, meta)
                }
                if (stamped != null) photoPath = stamped
            }
        } else if (f != null && f.exists() && f.length() == 0L) {
            runCatching { f.delete() }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = SafeModalDialogProperties) {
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
                    .heightIn(max = 640.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.40f)),
                color = HrmsExecBg
            ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("નવું સ્થળ અવલોકન (Field Observation)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontFamily = GujaratiFontFamily, color = ForestDeepGreen)
                GujaratiDropdown(label = "બીટ", selectedValue = beat, options = ForestCatalogs.beats, onSelected = { beat = it })
                OutlinedButton(
                    onClick = {
                        if (LocationHelper.hasLocationPermission(context)) {
                            scope.launch {
                                LocationHelper.getCurrentLocation(context)?.let {
                                    lat = it.latitude; lng = it.longitude
                                    onShowMessage("GPS મેળવાઈ ગયું ✓")
                                } ?: onShowMessage("GPS સિગ્નલ મળ્યું નથી.")
                            }
                        } else {
                            onShowMessage("કૃપા કરીને Location પરવાનગી આપો.")
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (lat != 0.0 || lng != 0.0) String.format(Locale.US, "GPS: %.5f, %.5f", lat, lng) else "GPS કોઓર્ડિનેટ્સ મેળવો",
                        fontFamily = GujaratiFontFamily
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = countText, onValueChange = { countText = it.filter(Char::isDigit) }, label = { Text("વૃક્ષ સંખ્યા") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = height, onValueChange = { height = it }, label = { Text("અંદાજિત ઊંચાઈ") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = girth, onValueChange = { girth = it }, label = { Text("Girth (ઘેરાવો)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                GujaratiDropdown(label = "વૃક્ષની સ્થિતિ", selectedValue = condition, options = FloraKeyNormalizer.treeConditions, onSelected = { condition = it })
                GujaratiVoiceTextField(value = locationDesc, onValueChange = { locationDesc = it }, label = "સ્થળનું વર્ણન", onVoiceError = onShowMessage, modifier = Modifier.fillMaxWidth())
                GujaratiVoiceTextField(value = remarks, onValueChange = { remarks = it }, label = "નોંધ / Remarks", onVoiceError = onShowMessage, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val (file, uri) = PhotoWatermarkHelper.createCameraCaptureFile(context)
                            pendingFile = file
                            cameraLauncher.launch(uri)
                        }.onFailure { onShowMessage("કેમેરા ખોલવામાં ભૂલ.") }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (photoPath.isNotBlank()) "ફોટો લેવાઈ ગયો ✓" else "સ્થળ પરનો ફોટો લો", fontFamily = GujaratiFontFamily)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(12.dp)) {
                        Text("રદ કરો", fontFamily = GujaratiFontFamily)
                    }
                    Button(
                        onClick = {
                            onSave(
                                FloraFieldObservationEntity(
                                    id = "",
                                    ownerUid = "",
                                    treeId = treeId,
                                    latitude = lat,
                                    longitude = lng,
                                    date = DateTimeHelper.todayIso(),
                                    time = DateTimeHelper.currentTime(),
                                    beat = beat,
                                    observerName = session.displayName.ifBlank { session.role.badgeTitle },
                                    treeCount = (countText.toIntOrNull() ?: 1).coerceAtLeast(1),
                                    treeCondition = condition,
                                    approxHeight = height.trim(),
                                    girth = girth.trim(),
                                    photoPath = photoPath,
                                    locationDesc = locationDesc.trim(),
                                    remarks = remarks.trim()
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("સાચવો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        }
    }
}
