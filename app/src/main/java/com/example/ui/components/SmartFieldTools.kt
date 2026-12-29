package com.example.ui.components

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.UserRole
import com.example.ui.theme.ForestLeafGreen
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HrmsOfficialGreen
import com.example.ui.theme.SosEmergencyRed
import com.example.util.DateTimeHelper
import com.example.util.LocationHelper
import com.example.util.PhotoWatermarkHelper
import com.example.util.PhotoWatermarkMeta
import com.example.util.PinSecurityHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Reusable Gujarati Voice-to-Text OutlinedTextField using Android's standard Speech Recognizer Intent (gu-IN).
 * Requires zero RECORD_AUDIO runtime permission and gracefully falls back if speech service is unavailable.
 */
@Composable
fun GujaratiVoiceTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    singleLine: Boolean = false,
    testTagName: String? = null,
    onVoiceError: ((String) -> Unit)? = null
) {
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                val combined = if (value.isBlank()) spoken else "${value.trimEnd()} $spoken"
                onValueChange(combined)
            }
        }
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        minLines = minLines,
        singleLine = singleLine,
        trailingIcon = {
            IconButton(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "gu-IN")
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "gu-IN")
                        putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "ગુજરાતીમાં બોલો ($label)...")
                    }
                    try {
                        speechLauncher.launch(intent)
                    } catch (_: Exception) {
                        onVoiceError?.invoke("આ ફોનમાં ગુજરાતી વૉઇસ ટાઇપિંગ સેવા ઉપલબ્ધ નથી.")
                    }
                },
                modifier = if (testTagName != null) Modifier.testTag("${testTagName}_voice_btn") else Modifier
            ) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = "ગુજરાતી વૉઇસ ટાઇપિંગ ($label)",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        },
        modifier = modifier.then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
    )
}

/**
 * Reusable Geo-Tagged Camera + Gallery Photo Picker Row.
 * Automatically stamps Date, Time, GPS Lat/Long, Beat Name, and Staff Name watermark on every captured or uploaded photo.
 */
@Composable
fun GeoTaggedPhotoPickerRow(
    photoPath: String,
    latitude: Double,
    longitude: Double,
    beatName: String,
    staffName: String,
    onPhotoReady: (String) -> Unit,
    onMessage: ((String) -> Unit)? = null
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
    ) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists()) {
            isProcessing = true
            scope.launch {
                val meta = resolveMeta()
                val stamped = withContext(Dispatchers.IO) {
                    PhotoWatermarkHelper.stampWatermarkOnExistingFile(context, file.absolutePath, meta)
                }
                isProcessing = false
                if (stamped != null) {
                    onPhotoReady(stamped)
                    onMessage?.invoke("Geo-Tag વોટરમાર્ક સાથે ફોટો સેવ થયો.")
                }
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isProcessing = true
            scope.launch {
                val meta = resolveMeta()
                val stamped = withContext(Dispatchers.IO) {
                    PhotoWatermarkHelper.saveWatermarkedPhotoFromUri(context, uri, meta)
                }
                isProcessing = false
                if (stamped != null) {
                    onPhotoReady(stamped)
                    onMessage?.invoke("Geo-Tag વોટરમાર્ક સાથે ફોટો અપલોડ થયો.")
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    runCatching {
                        val (file, uri) = PhotoWatermarkHelper.createCameraCaptureFile(context)
                        pendingCameraFile = file
                        cameraLauncher.launch(uri)
                    }.onFailure {
                        onMessage?.invoke("કેમેરા ખોલવામાં ભૂલ આવી.")
                    }
                },
                enabled = !isProcessing,
                border = BorderStroke(1.2.dp, HrmsOfficialGreen),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White,
                    contentColor = HrmsOfficialGreen
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = "કેમેરા ફોટો", tint = HrmsOfficialGreen, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("કેમેરા", fontFamily = GujaratiFontFamily, color = HrmsOfficialGreen, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                enabled = !isProcessing,
                border = BorderStroke(1.2.dp, HrmsOfficialGreen),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White,
                    contentColor = HrmsOfficialGreen
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = "ગેલેરી ફોટો", tint = HrmsOfficialGreen, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("ગેલેરી", fontFamily = GujaratiFontFamily, color = HrmsOfficialGreen, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        if (isProcessing) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text("Geo-Tag વોટરમાર્ક લગાવી રહ્યું છે...", style = MaterialTheme.typography.labelSmall)
            }
        }
        if (photoPath.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PhotoPreviewThumb(photoPath, "Geo-Tagged ફોટો", Modifier.size(68.dp))
                Surface(
                    color = ForestLeafGreen.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.Verified, contentDescription = null, tint = ForestLeafGreen, modifier = Modifier.size(14.dp))
                        Text(
                            text = "Geo-Tag વોટરમાર્ક સક્રિય",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForestLeafGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

/**
 * 4-Digit PIN Setup & Verification Dialog for Forester (Super Admin) and Beat Guards.
 * Never hardcodes plaintext PINs: uses first-run PIN creation when unset, and verifies salted SHA-256 hash when set.
 */
@Composable
fun RolePinLockDialog(
    targetRole: UserRole,
    existingPinHash: String,
    onDismiss: () -> Unit,
    onPinVerified: () -> Unit,
    onPinCreated: (String) -> Unit
) {
    val isSetupMode = existingPinHash.isBlank()
    val roleTierName = targetRole.gujaratiTitle

    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "PIN સુરક્ષા",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (isSetupMode) "4-અંકનો સુરક્ષા PIN સેટ કરો" else "4-અંકનો સુરક્ષા PIN દાખલ કરો",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isSetupMode) {
                        "$roleTierName પ્રોફાઇલ અને POR/એડમિન ડેટાની સુરક્ષા માટે પ્રથમ વખત 4-અંકનો PIN બનાવો."
                    } else {
                        "$roleTierName પ્રોફાઇલ ખોલવા માટે તમારો 4-અંકનો સુરક્ષા PIN દાખલ કરો."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = pin,
                    onValueChange = { input ->
                        pin = input.filter(Char::isDigit).take(4)
                        errorText = null
                    },
                    label = { Text(if (isSetupMode) "નવો 4-અંકનો PIN" else "4-અંકનો PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("role_pin_input")
                )

                if (isSetupMode) {
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { input ->
                            confirmPin = input.filter(Char::isDigit).take(4)
                            errorText = null
                        },
                        label = { Text("PIN ફરીથી દાખલ કરો (Confirm)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("role_pin_confirm_input")
                    )
                }

                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        color = SosEmergencyRed,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!PinSecurityHelper.isValidPinFormat(pin)) {
                        errorText = "કૃપા કરીને બરાબર 4 અંકનો PIN દાખલ કરો."
                        return@Button
                    }
                    if (isSetupMode) {
                        if (pin != confirmPin) {
                            errorText = "બંને PIN સરખા નથી. ફરીથી ચકાસો."
                            return@Button
                        }
                        onPinCreated(pin)
                    } else {
                        if (PinSecurityHelper.verifyPin(pin, existingPinHash)) {
                            onPinVerified()
                        } else {
                            errorText = "ખોટો PIN! અનધિકૃત પ્રવેશ અટકાવવામાં આવ્યો છે."
                            pin = ""
                        }
                    }
                },
                modifier = Modifier.testTag("role_pin_confirm_button")
            ) {
                Text(if (isSetupMode) "PIN સેટ કરો અને આગળ વધો" else "ચકાસો અને અનલોક કરો")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}
