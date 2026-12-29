package com.example.ui.sos

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.SosAlertEntity
import com.example.data.local.SyncStatus
import com.example.data.model.SosStatus
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.LocationHelper
import com.example.util.PhotoWatermarkHelper
import com.example.util.PhotoWatermarkMeta
import com.example.util.ReportAndExportEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

internal fun parseSosPhotoPaths(raw: String): List<String> =
    raw.split("|").map { it.trim() }.filter { it.isNotBlank() }.distinct()

internal fun joinSosPhotoPaths(paths: List<String>): String =
    paths.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString("|")

@Composable
internal fun SosEmergencyContactsDialog(
    initialForesterPhone: String,
    initialRfoPhone: String,
    initialControlRoomPhone: String,
    onDismiss: () -> Unit,
    onSave: (foresterPhone: String, rfoPhone: String, controlRoomPhone: String) -> Unit,
    onCallControlRoom: (String) -> Unit
) {
    var foresterPhone by remember(initialForesterPhone) { mutableStateOf(initialForesterPhone) }
    var rfoPhone by remember(initialRfoPhone) { mutableStateOf(initialRfoPhone) }
    var controlRoomPhone by remember(initialControlRoomPhone) {
        mutableStateOf(initialControlRoomPhone.ifBlank { "112" })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(HeaderDeepGreen),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.SettingsPhone,
                        contentDescription = null,
                        tint = HeroPillGoldBg,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = "ઇમરજન્સી નંબર સેટ કરો",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = HeaderDeepGreen
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "તાત્કાલિક કોલ માટે સત્તાવાર મોબાઈલ નંબર અહીં સાચવો:",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.5.sp,
                    color = HrmsExecSlate
                )
                OutlinedTextField(
                    value = foresterPhone,
                    onValueChange = { foresterPhone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(15) },
                    label = { Text("વનપાલ (Forester) મોબાઈલ નંબર", fontFamily = GujaratiFontFamily, fontSize = 12.sp) },
                    placeholder = { Text("દા.ત. 9876543210", fontFamily = HeaderEnglishSansFamily) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null, tint = HeaderDeepGreen) },
                    shape = RoundedCornerShape(12.dp),
                    textStyle = LocalTextStyle.current.copy(
                        fontFamily = HeaderEnglishSansFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeaderDeepGreen,
                        unfocusedBorderColor = HrmsExecBorder,
                        focusedLabelColor = HeaderDeepGreen
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("sos_forester_phone_input")
                )
                OutlinedTextField(
                    value = rfoPhone,
                    onValueChange = { rfoPhone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(15) },
                    label = { Text("RFO મોબાઈલ નંબર", fontFamily = GujaratiFontFamily, fontSize = 12.sp) },
                    placeholder = { Text("દા.ત. 9876543211", fontFamily = HeaderEnglishSansFamily) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null, tint = HeaderDeepGreen) },
                    shape = RoundedCornerShape(12.dp),
                    textStyle = LocalTextStyle.current.copy(
                        fontFamily = HeaderEnglishSansFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeaderDeepGreen,
                        unfocusedBorderColor = HrmsExecBorder,
                        focusedLabelColor = HeaderDeepGreen
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("sos_rfo_phone_input")
                )
                OutlinedTextField(
                    value = controlRoomPhone,
                    onValueChange = { controlRoomPhone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(15) },
                    label = { Text("કંટ્રોલ રૂમ / 112 નંબર", fontFamily = GujaratiFontFamily, fontSize = 12.sp) },
                    placeholder = { Text("112", fontFamily = HeaderEnglishSansFamily) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    leadingIcon = { Icon(Icons.Filled.LocalPolice, contentDescription = null, tint = HeaderSosRed) },
                    trailingIcon = {
                        IconButton(
                            onClick = { onCallControlRoom(controlRoomPhone.ifBlank { "112" }) },
                            modifier = Modifier.testTag("sos_call_control_room_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Call,
                                contentDescription = "કંટ્રોલ રૂમ કોલ",
                                tint = HeaderSosRed
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    textStyle = LocalTextStyle.current.copy(
                        fontFamily = HeaderEnglishSansFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeaderDeepGreen,
                        unfocusedBorderColor = HrmsExecBorder,
                        focusedLabelColor = HeaderDeepGreen
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("sos_control_room_phone_input")
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("રદ કરો", fontFamily = GujaratiFontFamily, color = HrmsExecSlate)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        foresterPhone.trim(),
                        rfoPhone.trim(),
                        controlRoomPhone.trim().ifBlank { "112" }
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = HeaderDeepGreen,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("sos_save_contacts_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("સાચવો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SosMultiPhotoPicker(
    photos: List<String>,
    latitude: Double,
    longitude: Double,
    beatName: String,
    staffName: String,
    onPhotosChanged: (List<String>) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var isProcessing by remember { mutableStateOf(false) }

    suspend fun resolveMeta(): PhotoWatermarkMeta {
        var lat = latitude
        var lng = longitude
        if (lat == 0.0 && lng == 0.0 && LocationHelper.hasLocationPermission(context)) {
            LocationHelper.getCurrentLocation(context)?.let {
                lat = it.latitude
                lng = it.longitude
            }
        }
        return PhotoWatermarkMeta(
            date = DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso()),
            time = DateTimeHelper.currentTime(),
            latitude = lat,
            longitude = lng,
            beatName = beatName,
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
                    onPhotosChanged(photos + stamped)
                    onMessage("Geo-Tag ફોટો ઉમેરાયો.")
                } else {
                    onMessage("ફોટો સાચવવામાં ભૂલ આવી.")
                }
            }
        }
    }

    val multiGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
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
                    onPhotosChanged(photos + added)
                    onMessage("${added.size} ફોટા ઉમેરાયા.")
                } else {
                    onMessage("ફોટા લોડ કરવામાં ભૂલ આવી.")
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ઘટનાના ફોટા (એકથી વધુ ઉમેરો)",
                fontFamily = GujaratiFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = HeaderDeepGreen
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
            horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                border = BorderStroke(1.2.dp, HeaderDeepGreen),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White,
                    contentColor = HeaderDeepGreen
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("sos_camera_button")
            ) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = "કેમેરા", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("કેમેરા", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    multiGalleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                enabled = !isProcessing,
                border = BorderStroke(1.2.dp, HeaderDeepGreen),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White,
                    contentColor = HeaderDeepGreen
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("sos_gallery_button")
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = "ગેલેરી", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("ગેલેરી", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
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
                    text = "Geo-Tag વોટરમાર્ક લગાવી રહ્યું છે...",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 11.5.sp,
                    color = HrmsExecSlate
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
                    Box(modifier = Modifier.size(76.dp)) {
                        PhotoPreviewThumb(
                            photoPath = path,
                            contentDescription = "SOS ફોટો #${idx + 1}",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, HrmsExecBorder, RoundedCornerShape(10.dp))
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .clickable {
                                    val remaining = photos.toMutableList().apply { removeAt(idx) }
                                    onPhotosChanged(remaining)
                                },
                            contentAlignment = Alignment.TopEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(3.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.80f)),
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

@Composable
internal fun SosHistoryAlertCard(
    alert: SosAlertEntity,
    onShareWhatsApp: () -> Unit,
    onOpenMap: () -> Unit,
    onAdvanceStatus: (SosStatus) -> Unit
) {
    val st = SosStatus.safeValueOf(alert.status)
    val isResolved = st == SosStatus.RESOLVED
    val photos = remember(alert.photoPath) { parseSosPhotoPaths(alert.photoPath) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(
            width = 1.dp,
            color = if (isResolved) HrmsExecBorder else HeaderSosRed.copy(alpha = 0.35f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isResolved) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = if (isResolved) StatusPresentGreen else HeaderSosRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = alert.category,
                        fontFamily = GujaratiFontFamily,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isResolved) HeaderDeepGreen else HeaderSosRed,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = if (isResolved) StatusPresentGreen.copy(alpha = 0.14f) else HeaderSosRed.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = st.gujaratiLabel,
                        fontFamily = GujaratiFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isResolved) StatusPresentGreen else HeaderSosRed,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "${alert.dateTime} • ${alert.reportingStaff}",
                fontFamily = HeaderEnglishSansFamily,
                fontSize = 12.sp,
                color = HrmsExecSlate,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )

            if (alert.latitude != 0.0 || alert.longitude != 0.0) {
                Text(
                    text = String.format(Locale.US, "GPS: %.5f, %.5f", alert.latitude, alert.longitude),
                    fontFamily = HeaderEnglishSansFamily,
                    fontSize = 11.5.sp,
                    color = HeaderDeepGreen,
                    fontWeight = FontWeight.Medium,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }

            if (photos.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    photos.forEachIndexed { idx, path ->
                        PhotoPreviewThumb(
                            photoPath = path,
                            contentDescription = "SOS ઇતિહાસ ફોટો #${idx + 1}",
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, HrmsExecBorder, RoundedCornerShape(8.dp))
                        )
                    }
                }
            }

            if (alert.syncStatus != SyncStatus.SYNCED) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudUpload,
                        contentDescription = null,
                        tint = StatusWarningAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "ઓફલાઇન / ક્લાઉડ સિંક બાકી છે",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 11.sp,
                        color = StatusWarningAmber
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onShareWhatsApp,
                    border = BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HeaderDeepGreen),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("WhatsApp", fontFamily = HeaderEnglishSansFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                if (alert.latitude != 0.0 || alert.longitude != 0.0) {
                    OutlinedButton(
                        onClick = onOpenMap,
                        border = BorderStroke(1.dp, HeaderRoyalGold),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HeaderDeepGreen),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("નકશો", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (!isResolved) {
                    val nextStatus = when (st) {
                        SosStatus.CREATED, SosStatus.PENDING -> SosStatus.ACKNOWLEDGED
                        SosStatus.ACKNOWLEDGED -> SosStatus.ACTION_TAKEN
                        SosStatus.ACTION_TAKEN -> SosStatus.RESOLVED
                        SosStatus.RESOLVED -> SosStatus.RESOLVED
                    }
                    Button(
                        onClick = { onAdvanceStatus(nextStatus) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HeaderDeepGreen,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = nextStatus.gujaratiLabel.substringBefore(" ("),
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
