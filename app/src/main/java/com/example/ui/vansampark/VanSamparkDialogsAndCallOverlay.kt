package com.example.ui.vansampark

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.vansampark.VanSamparkCall
import com.example.data.vansampark.VanSamparkStaff
import com.example.data.vansampark.VanSamparkTimeFormat
import com.example.ui.theme.NotoSansGujaratiFontFamily
import kotlinx.coroutines.delay

internal val VsDeepGreen = Color(0xFF143627)
internal val VsLightGreen = Color(0xFF3E7A5D)
internal val VsGold = Color(0xFFB58D31)
internal val VsAlabaster = Color(0xFFF5F3EC)
internal val VsBorder = Color(0xFFE2DFD5)
internal val VsSentBubble = Color(0xFFE2F0E8)
internal val VsMuted = Color(0xFF56665B)
internal val VsCallRed = Color(0xFFDC2626)

private val GROUP_EMOJIS = listOf("🦁", "🌲", "🚙", "💧", "🔥", "📡", "🛡️")

internal fun dialPhoneOffline(context: Context, rawPhone: String, onShowMessage: (String) -> Unit) {
    val clean = rawPhone.filter { it.isDigit() || it == '+' }.trim()
    if (clean.length < 6) {
        onShowMessage("આ સંપર્ક માટે માન્ય મોબાઈલ નંબર ઉપલબ્ધ નથી.")
        return
    }
    runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")))
    }.onFailure {
        onShowMessage("ડાયલર ખોલી શકાયું નથી.")
    }
}

@Composable
fun CreateGroupDialog(
    staffList: List<VanSamparkStaff>,
    onDismiss: () -> Unit,
    onCreate: (groupName: String, iconEmoji: String, members: List<VanSamparkStaff>) -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    var selectedEmoji by remember { mutableStateOf(GROUP_EMOJIS.first()) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, VsBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(VsLightGreen)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "નવું ઓફિશિયલ ગ્રુપ બનાવો",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                    }
                }
                HorizontalDivider(thickness = 2.dp, color = VsGold)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it; errorMsg = null },
                        label = { Text("ગ્રુપનું નામ *", fontFamily = NotoSansGujaratiFontFamily) },
                        placeholder = { Text("દા.ત. દુબડી બીટ પેટ્રોલિંગ ટીમ", fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vs_group_name_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = VsDeepGreen,
                            unfocusedBorderColor = VsBorder,
                            focusedLabelColor = VsDeepGreen
                        )
                    )

                    Text(
                        text = "ગ્રુપ આઇકોન પસંદ કરો",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VsDeepGreen
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        GROUP_EMOJIS.forEach { emoji ->
                            val selected = selectedEmoji == emoji
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) VsSentBubble else VsAlabaster)
                                    .border(if (selected) 2.dp else 1.dp, if (selected) VsLightGreen else VsBorder, CircleShape)
                                    .clickable { selectedEmoji = emoji }
                            ) {
                                Text(text = emoji, fontSize = 19.sp)
                            }
                        }
                    }

                    Text(
                        text = "સભ્યો પસંદ કરો (${selectedIds.size})",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VsDeepGreen
                    )

                    if (staffList.isEmpty()) {
                        Text(
                            text = "હાલ અન્ય રજીસ્ટર્ડ સ્ટાફ દેખાતો નથી. તમે એકલા ગ્રુપ બનાવી શકો છો.",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 12.sp,
                            color = VsMuted
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(staffList, key = { it.uid }) { staff ->
                                val checked = staff.uid in selectedIds
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (checked) VsSentBubble.copy(alpha = 0.6f) else VsAlabaster,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedIds = if (checked) selectedIds - staff.uid else selectedIds + staff.uid
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = {
                                                selectedIds = if (checked) selectedIds - staff.uid else selectedIds + staff.uid
                                            },
                                            colors = CheckboxDefaults.colors(checkedColor = VsDeepGreen)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = staff.displayName,
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = VsDeepGreen,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${staff.rank} • ${staff.beat}",
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontSize = 11.sp,
                                                color = VsMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    errorMsg?.let {
                        Text(it, fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.sp, color = VsCallRed)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("રદ કરો", fontFamily = NotoSansGujaratiFontFamily, color = VsDeepGreen)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (groupName.trim().isBlank()) {
                                    errorMsg = "કૃપા કરીને ગ્રુપનું નામ લખો."
                                } else {
                                    val chosen = staffList.filter { it.uid in selectedIds }
                                    onCreate(groupName.trim(), selectedEmoji, chosen)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = VsDeepGreen),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("vs_create_group_confirm_btn")
                        ) {
                            Text("ગ્રુપ બનાવો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CallModeChooserDialog(
    targetName: String,
    targetPhone: String,
    isVideo: Boolean,
    onDismiss: () -> Unit,
    onDirectMobileCall: () -> Unit,
    onInAppVoipCall: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, VsBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isVideo) "વીડિયો કોલ કરો" else "ઓડિયો કોલ કરો",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = VsDeepGreen
                )
                Text(
                    text = targetName,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 13.5.sp,
                    color = VsMuted
                )

                // Option 1: Offline Direct Mobile Call
                Button(
                    onClick = onDirectMobileCall,
                    colors = ButtonDefaults.buttonColors(containerColor = VsLightGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("vs_call_direct_mobile_btn")
                ) {
                    Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = "સીધો મોબાઈલ કોલ (ઓફલાઈન)",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp
                        )
                        Text(
                            text = if (targetPhone.isNotBlank()) targetPhone else "જંગલમાં ઓછા નેટવર્ક માટે શ્રેષ્ઠ",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                // Option 2: In-App VoIP / Video Call (Firestore Signaling)
                OutlinedButton(
                    onClick = onInAppVoipCall,
                    border = BorderStroke(1.dp, VsDeepGreen),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = VsDeepGreen),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("vs_call_in_app_btn")
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Filled.Videocam else Icons.Filled.PhoneInTalk,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = if (isVideo) "ઇન-એપ વીડિયો કોલ" else "ઇન-એપ ઓડિયો કોલ",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp
                        )
                        Text(
                            text = "Firestore સિગ્નલિંગ કોલ",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 11.sp,
                            color = VsMuted
                        )
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .heightIn(min = 48.dp)
                ) {
                    Text("રદ કરો", fontFamily = NotoSansGujaratiFontFamily, color = VsMuted)
                }
            }
        }
    }
}

@Composable
fun AttachmentPickerDialog(
    onDismiss: () -> Unit,
    onPickGallery: () -> Unit,
    onOpenGpsCamera: () -> Unit,
    onSendLocation: () -> Unit,
    onPickDocument: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, VsBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ફાઇલ અથવા લોકેશન મોકલો",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = VsDeepGreen
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AttachTile("ફોટો / ગેલેરી", Icons.Filled.PhotoLibrary, VsLightGreen, Modifier.weight(1f)) {
                        onDismiss(); onPickGallery()
                    }
                    AttachTile("GPS કેમેરો", Icons.Filled.CameraAlt, VsDeepGreen, Modifier.weight(1f)) {
                        onDismiss(); onOpenGpsCamera()
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AttachTile("લાઈવ લોકેશન", Icons.Filled.LocationOn, Color(0xFFB45309), Modifier.weight(1f)) {
                        onDismiss(); onSendLocation()
                    }
                    AttachTile("PDF / ડોક્યુમેન્ટ", Icons.Filled.Description, Color(0xFF1D4ED8), Modifier.weight(1f)) {
                        onDismiss(); onPickDocument()
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = VsAlabaster,
        border = BorderStroke(1.dp, VsBorder),
        modifier = modifier
            .heightIn(min = 84.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f))
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = VsDeepGreen,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

@Composable
fun ActiveVanSamparkCallOverlay(
    call: VanSamparkCall,
    currentUid: String,
    onAccept: () -> Unit,
    onEnd: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isIncoming = call.receiverId == currentUid && call.status == VanSamparkCall.STATUS_RINGING
    val isVideo = call.type == VanSamparkCall.TYPE_VIDEO
    val peerName = if (call.callerId == currentUid) call.receiverName.ifBlank { "વન સ્ટાફ" }
        else call.callerName.ifBlank { "વન સ્ટાફ" }
    val peerPhone = if (call.callerId == currentUid) call.receiverPhone else call.callerPhone

    var isMuted by remember { mutableStateOf(false) }
    var isSpeaker by remember { mutableStateOf(isVideo) }
    var useFrontCam by remember { mutableStateOf(true) }
    var elapsedSec by remember(call.status) { mutableIntStateOf(0) }
    var hasCamPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val camPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCamPermission = granted }

    LaunchedEffect(isVideo) {
        if (isVideo && !hasCamPermission) {
            camPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(call.status) {
        if (call.status == VanSamparkCall.STATUS_ACCEPTED) {
            while (true) {
                delay(1000L)
                elapsedSec += 1
            }
        }
    }

    DisposableEffect(isSpeaker, isMuted) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        runCatching {
            am?.isMicrophoneMute = isMuted
            @Suppress("DEPRECATION")
            am?.isSpeakerphoneOn = isSpeaker
        }
        onDispose {
            runCatching {
                am?.isMicrophoneMute = false
            }
        }
    }

    val pulse by rememberInfiniteTransition(label = "call_pulse").animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "scale"
    )

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(VsDeepGreen)
        ) {
            // Optional local CameraX preview on Video Call when CAMERA permission granted
            if (isVideo && hasCamPermission && call.status != VanSamparkCall.STATUS_ENDED) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
                    },
                    update = { previewView ->
                        val future = ProcessCameraProvider.getInstance(context)
                        future.addListener({
                            runCatching {
                                val provider = future.get()
                                val preview = Preview.Builder().build().also {
                                    it.setSurfaceProvider(previewView.surfaceProvider)
                                }
                                val selector = if (useFrontCam) {
                                    CameraSelector.DEFAULT_FRONT_CAMERA
                                } else {
                                    CameraSelector.DEFAULT_BACK_CAMERA
                                }
                                provider.unbindAll()
                                provider.bindToLifecycle(lifecycleOwner, selector, preview)
                            }
                        }, ContextCompat.getMainExecutor(context))
                    },
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(VsDeepGreen.copy(alpha = 0.52f))
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top info
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = RoundedCornerShape(999.dp), color = VsGold.copy(alpha = 0.22f)) {
                        Text(
                            text = if (isVideo) "વન સંપર્ક • વીડિયો કોલ" else "વન સંપર્ક • ઓડિયો કોલ",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF0EAD6),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(104.dp)
                            .scale(if (call.status == VanSamparkCall.STATUS_RINGING) pulse else 1f)
                            .clip(CircleShape)
                            .background(VsLightGreen)
                            .border(3.dp, VsGold, CircleShape)
                    ) {
                        Text(
                            text = peerName.trim().firstOrNull()?.uppercase() ?: "વ",
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = peerName,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = when {
                            isIncoming -> "ઇનકમિંગ કોલ..."
                            call.status == VanSamparkCall.STATUS_ACCEPTED -> "જોડાયેલ • ${VanSamparkTimeFormat.formatDuration(elapsedSec)}"
                            else -> "રિંગ વાગી રહી છે..."
                        },
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 14.sp,
                        color = Color(0xFFF0EAD6)
                    )
                    Text(
                        text = "સુરક્ષિત Firestore સિગ્નલિંગ • ઓછા નેટવર્કમાં સીધો મોબાઈલ કોલ વાપરો",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    if (peerPhone.isNotBlank()) {
                        OutlinedButton(
                            onClick = { dialPhoneOffline(context, peerPhone, onShowMessage) },
                            border = BorderStroke(1.dp, VsGold),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("સીધો મોબાઈલ કોલ", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Bottom Controls
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    if (!isIncoming) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CallRoundButton(
                                icon = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                label = "મ્યૂટ",
                                bg = if (isMuted) Color.White else Color.White.copy(alpha = 0.16f),
                                fg = if (isMuted) VsDeepGreen else Color.White,
                                onClick = { isMuted = !isMuted }
                            )
                            CallRoundButton(
                                icon = if (isSpeaker) Icons.Filled.VolumeUp else Icons.Filled.VolumeDown,
                                label = "સ્પીકર",
                                bg = if (isSpeaker) Color.White else Color.White.copy(alpha = 0.16f),
                                fg = if (isSpeaker) VsDeepGreen else Color.White,
                                onClick = { isSpeaker = !isSpeaker }
                            )
                            if (isVideo) {
                                CallRoundButton(
                                    icon = Icons.Filled.Cameraswitch,
                                    label = "કેમેરા",
                                    bg = Color.White.copy(alpha = 0.16f),
                                    fg = Color.White,
                                    onClick = { useFrontCam = !useFrontCam }
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(36.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isIncoming) {
                            CallRoundButton(
                                icon = Icons.Filled.Call,
                                label = "ઉપડો",
                                bg = Color(0xFF16A34A),
                                fg = Color.White,
                                sizeDp = 64,
                                onClick = onAccept
                            )
                        }
                        CallRoundButton(
                            icon = Icons.Filled.CallEnd,
                            label = if (isIncoming) "કાપો" else "કોલ બંધ",
                            bg = VsCallRed,
                            fg = Color.White,
                            sizeDp = 64,
                            onClick = onEnd
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CallRoundButton(
    icon: ImageVector,
    label: String,
    bg: Color,
    fg: Color,
    sizeDp: Int = 54,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(bg)
                .clickable(onClick = onClick)
        ) {
            Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size((sizeDp * 0.44).dp))
        }
        Text(
            text = label,
            fontFamily = NotoSansGujaratiFontFamily,
            fontSize = 11.5.sp,
            color = Color.White.copy(alpha = 0.9f)
        )
    }
}
