package com.example.ui.wildlife

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.example.R
import com.example.data.model.BiodiversityCategory
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.LocationHelper
import com.example.util.PhotoWatermarkHelper
import com.example.util.PhotoWatermarkMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal const val PBR_CUSTOM_OPTION_LABEL = "+ અન્ય (જાતે લખો)"
internal const val PBR_PHOTO_DELIMITER = "|"

@DrawableRes
internal fun BiodiversityCategory.uiIconRes(): Int = when (this) {
    BiodiversityCategory.ANIMALS -> R.drawable.ic_pbr_animal
    BiodiversityCategory.BIRDS -> R.drawable.ic_pbr_bird
    BiodiversityCategory.REPTILES -> R.drawable.ic_pbr_reptile
    BiodiversityCategory.TREES -> R.drawable.ic_pbr_tree
    BiodiversityCategory.SHRUBS_HERBS -> R.drawable.ic_pbr_sprout
    BiodiversityCategory.CLIMBERS -> R.drawable.ic_pbr_climber
    BiodiversityCategory.GRASS -> R.drawable.ic_pbr_grass
    BiodiversityCategory.INSECTS -> R.drawable.ic_pbr_insect
}

internal fun parseMultiPhotoPaths(raw: String): List<String> =
    raw.split(PBR_PHOTO_DELIMITER)
        .map { it.trim() }
        .filter { it.isNotBlank() }

internal fun joinMultiPhotoPaths(paths: List<String>): String =
    paths.map { it.trim() }.filter { it.isNotBlank() }.joinToString(PBR_PHOTO_DELIMITER)

/**
 * Strict 100% Unified Chip Style for entire PBR screen & form:
 * - Active / Selected: bg #0B3624, white text/icon, #D4AF37/70% border, shadow
 * - Inactive: bg white, #0B3624 text/icon, #E2E8F0 border
 */
@Composable
internal fun PbrUniformChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    count: Int? = null,
    isTabularCount: Boolean = true,
    testTag: String? = null
) {
    val bgColor = if (selected) HeaderDeepGreen else Color.White
    val contentColor = if (selected) Color.White else HeaderDeepGreen
    val borderStroke = if (selected) {
        BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.70f))
    } else {
        BorderStroke(1.dp, HrmsExecBorder)
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = bgColor,
            border = borderStroke,
            shadowElevation = if (selected) 2.dp else 0.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                softWrap = false,
                maxLines = 1
            )
            if (count != null) {
                Text(
                    text = "($count)",
                    fontFamily = HeaderEnglishSansFamily,
                    fontSize = 11.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) HeroPillGoldBg else HeaderDeepGreen.copy(alpha = 0.8f),
                    style = if (isTabularCount) {
                        LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    } else {
                        LocalTextStyle.current
                    }
                )
            }
        }
        }
    }
}

/**
 * Uniform section header banner:
 * bg-[#0B3624]/8, left 3dp #0B3624 bar, rounded right 8dp, 13sp bold #0B3624.
 */
@Composable
internal fun PbrFormSectionBanner(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
            .background(HeaderDeepGreen.copy(alpha = 0.08f))
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(HeaderDeepGreen)
        )
        Text(
            text = title,
            fontFamily = GujaratiFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = HeaderDeepGreen,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

/**
 * Dropdown selector with built-in "+ અન્ય (જાતે લખો)" option that reveals
 * an inline input box + "ઉમેરો (+)" button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PbrDropdownWithCustom(
    label: String,
    selectedValue: String,
    options: List<String>,
    onSelected: (String) -> Unit,
    customInputLabel: String = "અન્ય વિગત / નામ લખો",
    testTagPrefix: String? = null
) {
    var expanded by remember { mutableStateOf(false) }
    var customOptions by remember { mutableStateOf<List<String>>(emptyList()) }
    var showCustomInput by remember { mutableStateOf(false) }
    var customText by remember { mutableStateOf("") }

    val allOptions = remember(options, customOptions) {
        (options + customOptions).distinct().filter { it.isNotBlank() } + PBR_CUSTOM_OPTION_LABEL
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = if (showCustomInput) PBR_CUSTOM_OPTION_LABEL else selectedValue,
                onValueChange = {},
                readOnly = true,
                label = { Text(label, fontFamily = GujaratiFontFamily) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HeaderDeepGreen,
                    unfocusedBorderColor = HrmsExecBorder,
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .then(if (testTagPrefix != null) Modifier.testTag("${testTagPrefix}_dropdown") else Modifier)
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = Color.White
            ) {
                allOptions.forEach { option ->
                    val isCustomAction = option == PBR_CUSTOM_OPTION_LABEL
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option,
                                fontFamily = GujaratiFontFamily,
                                fontWeight = if (isCustomAction) FontWeight.Bold else FontWeight.Normal,
                                color = if (isCustomAction) HeaderDeepGreen else HrmsExecSlateDark
                            )
                        },
                        onClick = {
                            expanded = false
                            if (isCustomAction) {
                                showCustomInput = true
                            } else {
                                showCustomInput = false
                                onSelected(option)
                            }
                        }
                    )
                }
            }
        }

        if (showCustomInput) {
            PbrInlineCustomAdder(
                value = customText,
                onValueChange = { customText = it },
                placeholder = customInputLabel,
                testTagPrefix = testTagPrefix,
                onAdd = {
                    val trimmed = customText.trim()
                    if (trimmed.isNotEmpty()) {
                        if (trimmed !in options && trimmed !in customOptions) {
                            customOptions = customOptions + trimmed
                        }
                        onSelected(trimmed)
                        customText = ""
                        showCustomInput = false
                    }
                }
            )
        }
    }
}

@Composable
internal fun PbrInlineCustomAdder(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onAdd: () -> Unit,
    testTagPrefix: String? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = HeaderDeepGreen.copy(alpha = 0.05f),
        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = {
                    Text(
                        text = placeholder,
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = HeaderDeepGreen,
                    unfocusedBorderColor = HrmsExecBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .then(if (testTagPrefix != null) Modifier.testTag("${testTagPrefix}_custom_input") else Modifier)
            )
            Button(
                onClick = onAdd,
                enabled = value.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HeaderDeepGreen,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .then(if (testTagPrefix != null) Modifier.testTag("${testTagPrefix}_custom_add_btn") else Modifier)
            ) {
                Text(
                    text = "ઉમેરો (+)",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Multi-angle Geo-Tagged Photo Slot supporting:
 * - Camera capture (appends GPS-watermarked photo)
 * - Multi-photo gallery picker (PickMultipleVisualMedia — select multiple photos at once!)
 * - Thumbnail Grid preview with top-right "×" Remove button on every photo
 * - Uniform height (42.dp visual inside 48.dp touch target) & #0B3624 border
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MultiAngleGeoTaggedPhotoSlot(
    title: String,
    photoPathsRaw: String,
    lat: Double,
    lng: Double,
    beat: String,
    staffName: String,
    onPhotosChanged: (String) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var isProcessing by remember { mutableStateOf(false) }

    val photos = remember(photoPathsRaw) { parseMultiPhotoPaths(photoPathsRaw) }

    suspend fun resolveMeta(): PhotoWatermarkMeta {
        var resolvedLat = lat
        var resolvedLng = lng
        if (resolvedLat == 0.0 && resolvedLng == 0.0 && LocationHelper.hasLocationPermission(context)) {
            LocationHelper.getCurrentLocation(context)?.let {
                resolvedLat = it.latitude
                resolvedLng = it.longitude
            }
        }
        return PhotoWatermarkMeta(
            date = DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso()),
            time = DateTimeHelper.currentTime(),
            latitude = resolvedLat,
            longitude = resolvedLng,
            beatName = beat,
            staffName = staffName
        )
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val file = pendingCameraFile
        if (ok && file != null && file.exists()) {
            isProcessing = true
            scope.launch {
                val meta = resolveMeta()
                val stamped = withContext(Dispatchers.IO) {
                    PhotoWatermarkHelper.stampWatermarkOnExistingFile(context, file.absolutePath, meta)
                }
                isProcessing = false
                if (stamped != null) {
                    val updated = photos + stamped
                    onPhotosChanged(joinMultiPhotoPaths(updated))
                    onMessage("Geo-Tag વોટરમાર્ક સાથે ફોટો ઉમેરાયો.")
                }
            }
        }
    }

    val multiGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            isProcessing = true
            scope.launch {
                val meta = resolveMeta()
                val added = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        PhotoWatermarkHelper.saveWatermarkedPhotoFromUri(context, uri, meta)
                    }
                }
                isProcessing = false
                if (added.isNotEmpty()) {
                    val updated = photos + added
                    onPhotosChanged(joinMultiPhotoPaths(updated))
                    onMessage("${added.size} ફોટા Geo-Tag વોટરમાર્ક સાથે ઉમેરાયા.")
                } else {
                    onMessage("ફોટા લોડ કરવામાં ભૂલ આવી.")
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, HrmsExecBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HeaderDeepGreen,
                    modifier = Modifier.weight(1f)
                )
                if (photos.isNotEmpty()) {
                    Surface(
                        color = HeaderDeepGreen.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "${photos.size} ફોટા",
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val (file, uri) = PhotoWatermarkHelper.createCameraCaptureFile(context)
                            pendingCameraFile = file
                            cameraLauncher.launch(uri)
                        }.onFailure {
                            onMessage("કેમેરા ખોલવામાં ભૂલ આવી.")
                        }
                    },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HeaderDeepGreen),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White,
                        contentColor = HeaderDeepGreen
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoCamera,
                        contentDescription = "કેમેરા ફોટો",
                        tint = HeaderDeepGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "કેમેરા",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HeaderDeepGreen,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = {
                        multiGalleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HeaderDeepGreen),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White,
                        contentColor = HeaderDeepGreen
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = "ગેલેરીમાંથી એકથી વધુ ફોટા",
                        tint = HeaderDeepGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "ગેલેરી (+)",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HeaderDeepGreen,
                        maxLines = 1
                    )
                }
            }

            if (isProcessing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = HeaderDeepGreen
                    )
                    Text(
                        text = "Geo-Tag વોટરમાર્ક લાગી રહ્યું છે...",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 11.5.sp,
                        color = HeaderDeepGreen
                    )
                }
            }

            if (photos.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    photos.forEachIndexed { idx, path ->
                        Box(modifier = Modifier.size(78.dp)) {
                            PhotoPreviewThumb(
                                photoPath = path,
                                contentDescription = "$title #${idx + 1}",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(36.dp)
                                    .clickable {
                                        val remaining = photos.toMutableList().apply { removeAt(idx) }
                                        onPhotosChanged(joinMultiPhotoPaths(remaining))
                                    }
                                    .padding(4.dp),
                                contentAlignment = Alignment.TopEnd
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.78f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "ફોટો કાઢો",
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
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
