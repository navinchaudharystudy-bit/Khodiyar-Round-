package com.example.ui.register

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderEnglishSansFamily
import java.io.File
import java.util.Locale

val RegTabularStyle = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

@Composable
fun RegisterTopHeader(
    title: String,
    subtitle: String = "ગુજરાત વન વિભાગ • ખોડિયાર રાઉન્ડ",
    accentColor: Color = RegDeepGreen,
    onBack: () -> Unit,
    rightAction: (@Composable () -> Unit)? = null
) {
    Surface(
        color = accentColor,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("register_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "પાછા જાઓ",
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                    Text(
                        text = title,
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontFamily = GujaratiFontFamily,
                        fontSize = 10.5.sp,
                        color = RegRoyalGoldSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (rightAction != null) {
                    rightAction()
                }
            }
            HorizontalDivider(thickness = 2.dp, color = RegRoyalGold)
        }
    }
}

@Composable
fun RegisterCounterStrip(
    stats: List<Pair<String, String>>,
    accentColor: Color = RegDeepGreen,
    addLabel: String = "નવી એન્ટ્રી",
    onAddClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = RegCreamWhite),
        border = BorderStroke(1.dp, RegRoyalGold.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                stats.forEach { (label, count) ->
                    Column {
                        Text(
                            text = count,
                            style = RegTabularStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                            color = accentColor
                        )
                        Text(
                            text = label,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF475569),
                            maxLines = 1
                        )
                    }
                }
            }
            Button(
                onClick = onAddClick,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = RegRoyalGoldSoft, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = addLabel,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun RegisterTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    numeric: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    readOnly: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        readOnly = readOnly,
        label = {
            Text(label, fontFamily = GujaratiFontFamily, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        placeholder = if (placeholder.isNotBlank()) {
            { Text(placeholder, fontFamily = GujaratiFontFamily, fontSize = 12.sp) }
        } else null,
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        textStyle = if (numeric) RegTabularStyle.copy(fontSize = 13.5.sp) else LocalTextStyle.current.copy(fontFamily = GujaratiFontFamily, fontSize = 13.5.sp),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
            focusedBorderColor = RegDeepGreen,
            unfocusedBorderColor = Color(0xFFCBD5E1)
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun RegisterDropdownWithAdd(
    label: String,
    selected: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    onAddOption: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var newOptionText by remember { mutableStateOf("") }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            OutlinedTextField(
                value = selected,
                onValueChange = {},
                readOnly = true,
                label = {
                    Text(label, fontFamily = GujaratiFontFamily, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                trailingIcon = {
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = RegDeepGreen)
                },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = RegDeepGreen,
                    unfocusedBorderColor = Color(0xFFCBD5E1)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = true }
            )
            // Transparent overlay ensuring tap opens dropdown anywhere on field
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable { expanded = true }
            )
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(RegDeepGreen)
            ) {
                options.distinct().forEach { opt ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = opt,
                                fontFamily = GujaratiFontFamily,
                                color = if (opt == selected) RegRoyalGoldSoft else Color.White,
                                fontWeight = if (opt == selected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            onSelect(opt)
                            expanded = false
                        }
                    )
                }
            }
        }
        if (onAddOption != null) {
            Surface(
                onClick = {
                    newOptionText = ""
                    showAddDialog = true
                },
                shape = RoundedCornerShape(12.dp),
                color = RegDeepGreen,
                border = BorderStroke(1.dp, RegRoyalGold),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, contentDescription = "$label ઉમેરો", tint = RegRoyalGoldSoft)
                }
            }
        }
    }

    if (showAddDialog && onAddOption != null) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = RegCreamWhite,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text("નવો વિકલ્પ ઉમેરો ($label)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = RegDeepGreen, fontSize = 15.sp)
            },
            text = {
                RegisterTextField(
                    label = label,
                    value = newOptionText,
                    onValueChange = { newOptionText = it }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = newOptionText.trim()
                        if (clean.isNotBlank()) {
                            onAddOption(clean)
                            onSelect(clean)
                        }
                        showAddDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RegDeepGreen),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ઉમેરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("રદ કરો", fontFamily = GujaratiFontFamily, color = RegDeepGreen)
                }
            }
        )
    }
}

@Composable
fun RegisterGpsField(
    label: String = "GPS લોકેશન",
    value: String,
    onValueChange: (String) -> Unit,
    onLatLngFetched: ((Double, Double) -> Unit)? = null
) {
    val context = LocalContext.current
    var isFetching by remember { mutableStateOf(false) }

    fun triggerFetch() {
        isFetching = true
        RegisterHelpers.fetchHighAccuracyGps(
            context = context,
            onResult = { lat, lng, acc ->
                isFetching = false
                val text = String.format(Locale.US, "%.6f, %.6f", lat, lng)
                onValueChange(text)
                onLatLngFetched?.invoke(lat, lng)
                Toast.makeText(context, "GPS મેળવાયું (±${acc.toInt()}m): $text", Toast.LENGTH_SHORT).show()
            },
            onFailure = { msg ->
                isFetching = false
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) triggerFetch()
        else Toast.makeText(context, "GPS માટે લોકેશન પરવાનગી આપો.", Toast.LENGTH_SHORT).show()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label, fontFamily = GujaratiFontFamily, fontSize = 12.sp) },
            placeholder = { Text("21.504923, 70.478518", style = RegTabularStyle.copy(fontSize = 12.sp)) },
            singleLine = true,
            textStyle = RegTabularStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedBorderColor = RegDeepGreen,
                unfocusedBorderColor = Color(0xFFCBD5E1)
            ),
            modifier = Modifier.weight(1f)
        )
        Surface(
            onClick = {
                val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (hasPerm) triggerFetch()
                else permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            },
            shape = RoundedCornerShape(12.dp),
            color = RegDeepGreen,
            border = BorderStroke(1.2.dp, RegRoyalGold),
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isFetching) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = RegRoyalGoldSoft, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = "ઓટો-ફેચ GPS", tint = RegRoyalGoldSoft)
                }
            }
        }
    }
}

@Composable
fun RegisterPhotoField(
    label: String = "ફોટોગ્રાફ",
    photoPath: String,
    subFolder: String,
    onPhotoSelected: (String) -> Unit
) {
    val context = LocalContext.current
    var pendingCameraPath by remember { mutableStateOf<String?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val saved = RegisterHelpers.copyUriPhotoToLocal(context, uri, subFolder)
            if (saved != null) onPhotoSelected(saved)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val p = pendingCameraPath
        pendingCameraPath = null
        if (ok && p != null && File(p).exists()) {
            onPhotoSelected(p)
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runCatching {
                val dir = File(context.filesDir, "register_photos/$subFolder").apply { mkdirs() }
                val file = File(dir, "cam_${System.currentTimeMillis()}.jpg")
                pendingCameraPath = file.absolutePath
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                cameraLauncher.launch(uri)
            }.onFailure {
                Toast.makeText(context, "કેમેરા ખોલવામાં ભૂલ આવી.", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "કેમેરા પરવાનગી આપો.", Toast.LENGTH_SHORT).show()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = RegDeepGreen)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = {
                    val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    if (hasCam) {
                        runCatching {
                            val dir = File(context.filesDir, "register_photos/$subFolder").apply { mkdirs() }
                            val file = File(dir, "cam_${System.currentTimeMillis()}.jpg")
                            pendingCameraPath = file.absolutePath
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                            cameraLauncher.launch(uri)
                        }.onFailure {
                            Toast.makeText(context, "કેમેરા ખોલવામાં ભૂલ આવી.", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        cameraPermLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, RegDeepGreen),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp), tint = RegDeepGreen)
                Spacer(Modifier.width(5.dp))
                Text("કેમેરા", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RegDeepGreen)
            }
            OutlinedButton(
                onClick = {
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, RegDeepGreen),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp), tint = RegDeepGreen)
                Spacer(Modifier.width(5.dp))
                Text("ગેલેરી", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RegDeepGreen)
            }
        }
        if (photoPath.isNotBlank() && File(photoPath).exists()) {
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                PhotoPreviewThumb(photoPath, label)
            }
        }
    }
}

@Composable
fun RegisterFormFooter(
    saveLabel: String = "સેવ કરો",
    accentColor: Color = RegDeepGreen,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    Surface(
        color = RegCreamWhite,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
            HorizontalDivider(color = RegRoyalGold.copy(alpha = 0.6f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accentColor),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = accentColor),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text("રદ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onSave,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text(saveLabel, fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

@Composable
fun RegisterReportPickerDialog(
    title: String = "રિપોર્ટ બનાવો",
    onDismiss: () -> Unit,
    onPickPdf: () -> Unit,
    onPickExcel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RegCreamWhite,
        shape = RoundedCornerShape(18.dp),
        title = {
            Text(title, fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = RegDeepGreen)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onDismiss(); onPickPdf() },
                    colors = ButtonDefaults.buttonColors(containerColor = RegDeepGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = RegRoyalGoldSoft)
                    Spacer(Modifier.width(8.dp))
                    Text("PDF Report (A4 સત્તાવાર)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = Color.White)
                }
                OutlinedButton(
                    onClick = { onDismiss(); onPickExcel() },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.2.dp, RegDeepGreen),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.TableChart, contentDescription = null, tint = RegDeepGreen)
                    Spacer(Modifier.width(8.dp))
                    Text("Excel Sheet (.csv)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = RegDeepGreen)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("બંધ કરો", fontFamily = GujaratiFontFamily, color = RegDeepGreen)
            }
        }
    )
}

@Composable
fun RegisterSectionHeader(title: String, color: Color = RegDeepGreen) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(RegRoyalGold)
        )
        Text(
            text = title,
            fontFamily = GujaratiFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.5.sp,
            color = color
        )
    }
}
