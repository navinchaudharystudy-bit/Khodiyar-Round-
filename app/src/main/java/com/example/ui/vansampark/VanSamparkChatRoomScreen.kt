package com.example.ui.vansampark

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.vansampark.*
import com.example.ui.theme.NotoSansGujaratiFontFamily
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@SuppressLint("MissingPermission")
@Composable
fun VanSamparkChatRoomScreen(
    room: ChatRoom,
    currentUid: String,
    currentName: String,
    currentPhone: String,
    peerStaff: VanSamparkStaff?,
    onBack: () -> Unit,
    onOpenGpsCamera: () -> Unit,
    onStartInAppCall: (VanSamparkCall) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val voiceHelper = remember(context) { VanSamparkVoiceHelper(context) }

    val messages by remember(room.id) {
        VanSamparkRepository.observeMessages(context, room.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var draft by remember { mutableStateOf("") }
    var showAttachDialog by remember { mutableStateOf(false) }
    var callDialogMode by remember { mutableStateOf<Boolean?>(null) } // null, false=audio, true=video
    var isRecording by remember { mutableStateOf(false) }
    var recordSec by remember { mutableIntStateOf(0) }
    var playingMsgId by remember { mutableStateOf<String?>(null) }
    var isUploading by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    LaunchedEffect(room.id) {
        VanSamparkRepository.markRoomRead(context, room.id, currentUid)
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordSec = 0
            while (isRecording) {
                delay(1000L)
                recordSec += 1
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            voiceHelper.stopPlayback()
            if (isRecording) voiceHelper.stopRecording()
        }
    }

    fun sendMedia(uri: Uri, type: String, fileName: String) {
        isUploading = true
        scope.launch {
            val remoteUrl = VanSamparkRepository.uploadMediaFile(context, room.id, uri, fileName)
            VanSamparkRepository.sendMessage(
                context = context,
                room = room,
                message = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    roomId = room.id,
                    senderId = currentUid,
                    senderName = currentName,
                    type = type,
                    mediaUrl = remoteUrl,
                    fileName = fileName
                )
            )
            isUploading = false
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) sendMedia(uri, ChatMessage.TYPE_IMAGE, "chat_photo_${System.currentTimeMillis()}.jpg")
    }

    val docPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var name = "document.pdf"
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) name = c.getString(0) ?: name
                }
            }
            sendMedia(uri, ChatMessage.TYPE_DOCUMENT, name)
        }
    }

    fun fetchAndSendLocation() {
        val fused = LocationServices.getFusedLocationProviderClient(context)
        fused.lastLocation.addOnSuccessListener { loc ->
            if (loc != null) {
                scope.launch {
                    VanSamparkRepository.sendMessage(
                        context = context,
                        room = room,
                        message = ChatMessage(
                            id = UUID.randomUUID().toString(),
                            roomId = room.id,
                            senderId = currentUid,
                            senderName = currentName,
                            text = "GPS લોકેશન",
                            type = ChatMessage.TYPE_LOCATION,
                            latitude = loc.latitude,
                            longitude = loc.longitude
                        )
                    )
                }
            } else {
                onShowMessage("હાલ GPS લોકેશન મળ્યું નથી. GPS ચાલુ કરો.")
            }
        }.addOnFailureListener {
            onShowMessage("લોકેશન મેળવી શકાયું નથી.")
        }
    }

    val locPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) fetchAndSendLocation() else onShowMessage("લોકેશન મોકલવા માટે GPS પરવાનગી જરૂરી છે.")
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (voiceHelper.startRecording()) isRecording = true
            else onShowMessage("વોઈસ રેકોર્ડિંગ શરૂ કરી શકાયું નથી.")
        } else {
            onShowMessage("વોઈસ નોટ માટે માઈક્રોફોન પરવાનગી જરૂરી છે.")
        }
    }

    val title = room.displayTitle(currentUid)
    val subtitle = if (room.isGroup) {
        "${room.members.size.coerceAtLeast(1)} સભ્યો • ઓફિશિયલ ગ્રુપ"
    } else {
        VanSamparkTimeFormat.formatLastSeen(peerStaff?.lastSeenMillis ?: 0L, peerStaff?.isOnline == true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VsAlabaster)
            .imePadding()
    ) {
        // Unified #3E7A5D Header with #B58D31 bottom accent line
        Surface(color = VsLightGreen, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("vs_chat_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "પાછા જાઓ", tint = Color.White)
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(VsDeepGreen)
                            .border(1.dp, VsGold, CircleShape)
                    ) {
                        Text(
                            text = if (room.isGroup) room.iconEmoji else (title.firstOrNull()?.uppercase() ?: "વ"),
                            color = Color.White,
                            fontSize = if (room.isGroup) 17.sp else 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFFF0EAD6),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { callDialogMode = false }, modifier = Modifier.testTag("vs_chat_audio_call_btn")) {
                        Icon(Icons.Filled.Call, contentDescription = "ઓડિયો કોલ", tint = Color.White)
                    }
                    IconButton(onClick = { callDialogMode = true }, modifier = Modifier.testTag("vs_chat_video_call_btn")) {
                        Icon(Icons.Filled.Videocam, contentDescription = "વીડિયો કોલ", tint = Color.White)
                    }
                }
                HorizontalDivider(thickness = 2.dp, color = VsGold)
            }
        }

        // Messages list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, VsBorder)
                        ) {
                            Text(
                                text = "અહીં સુરક્ષિત ઓફિશિયલ સંદેશાઓ મોકલો.",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 12.5.sp,
                                color = VsMuted,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == currentUid
                ChatBubbleItem(
                    msg = msg,
                    isMine = isMine,
                    showSenderName = room.isGroup && !isMine,
                    isPlaying = playingMsgId == msg.id,
                    onTogglePlayVoice = {
                        if (playingMsgId == msg.id) {
                            voiceHelper.stopPlayback()
                            playingMsgId = null
                        } else if (msg.mediaUrl.isNotBlank()) {
                            playingMsgId = msg.id
                            voiceHelper.play(msg.mediaUrl) { playingMsgId = null }
                        }
                    },
                    onOpenLocation = {
                        val uri = Uri.parse("geo:${msg.latitude},${msg.longitude}?q=${msg.latitude},${msg.longitude}(GPS)")
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    },
                    onOpenMedia = {
                        if (msg.mediaUrl.isNotBlank()) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(msg.mediaUrl)))
                            }.onFailure { onShowMessage("ફાઇલ ખોલી શકાઈ નથી.") }
                        }
                    }
                )
            }
        }

        if (isUploading) {
            LinearProgressIndicator(color = VsLightGreen, modifier = Modifier.fillMaxWidth())
        }

        if (isRecording) {
            Surface(color = VsCallRed.copy(alpha = 0.1f), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "● વોઈસ રેકોર્ડ થઈ રહ્યું છે... ${VanSamparkTimeFormat.formatDuration(recordSec)}",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = VsCallRed
                    )
                    Text(
                        text = "મોકલવા માઈક દબાવો",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.5.sp,
                        color = VsDeepGreen
                    )
                }
            }
        }

        // Bottom Composer Bar
        Surface(color = Color.White, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { showAttachDialog = true },
                    modifier = Modifier.testTag("vs_chat_attach_btn")
                ) {
                    Icon(Icons.Filled.AddCircleOutline, contentDescription = "જોડો", tint = VsDeepGreen)
                }

                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = {
                        Text("મેસેજ લખો...", fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.5.sp)
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = VsLightGreen,
                        unfocusedBorderColor = VsBorder,
                        focusedContainerColor = VsAlabaster,
                        unfocusedContainerColor = VsAlabaster
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vs_chat_input")
                )

                if (draft.isBlank()) {
                    FilledIconButton(
                        onClick = {
                            if (isRecording) {
                                isRecording = false
                                val recorded = voiceHelper.stopRecording()
                                if (recorded != null) {
                                    val (file, secs) = recorded
                                    isUploading = true
                                    scope.launch {
                                        val url = VanSamparkRepository.uploadMediaFile(
                                            context, room.id, Uri.fromFile(file), file.name
                                        )
                                        VanSamparkRepository.sendMessage(
                                            context = context,
                                            room = room,
                                            message = ChatMessage(
                                                id = UUID.randomUUID().toString(),
                                                roomId = room.id,
                                                senderId = currentUid,
                                                senderName = currentName,
                                                type = ChatMessage.TYPE_VOICE,
                                                mediaUrl = url,
                                                fileName = file.name,
                                                voiceDurationSec = secs
                                            )
                                        )
                                        isUploading = false
                                    }
                                }
                            } else {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    if (voiceHelper.startRecording()) isRecording = true
                                    else onShowMessage("વોઈસ રેકોર્ડિંગ શરૂ કરી શકાયું નથી.")
                                } else {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (isRecording) VsCallRed else VsLightGreen,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("vs_chat_mic_btn")
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = if (isRecording) "બંધ કરો અને મોકલો" else "વોઈસ નોટ"
                        )
                    }
                } else {
                    FilledIconButton(
                        onClick = {
                            val text = draft.trim()
                            draft = ""
                            scope.launch {
                                VanSamparkRepository.sendMessage(
                                    context = context,
                                    room = room,
                                    message = ChatMessage(
                                        id = UUID.randomUUID().toString(),
                                        roomId = room.id,
                                        senderId = currentUid,
                                        senderName = currentName,
                                        text = text,
                                        type = ChatMessage.TYPE_TEXT
                                    )
                                )
                            }
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = VsDeepGreen,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("vs_chat_send_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "મોકલો")
                    }
                }
            }
        }
    }

    if (showAttachDialog) {
        AttachmentPickerDialog(
            onDismiss = { showAttachDialog = false },
            onPickGallery = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onOpenGpsCamera = onOpenGpsCamera,
            onSendLocation = {
                val hasLoc = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                if (hasLoc) fetchAndSendLocation() else locPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            },
            onPickDocument = {
                docPicker.launch(arrayOf("application/pdf", "application/*", "image/*"))
            }
        )
    }

    callDialogMode?.let { isVideo ->
        val phone = peerStaff?.phone.orEmpty()
        CallModeChooserDialog(
            targetName = title,
            targetPhone = phone,
            isVideo = isVideo,
            onDismiss = { callDialogMode = null },
            onDirectMobileCall = {
                callDialogMode = null
                dialPhoneOffline(context, phone, onShowMessage)
            },
            onInAppVoipCall = {
                callDialogMode = null
                val targetId = peerStaff?.uid ?: room.peerUid(currentUid).ifBlank { room.id }
                scope.launch {
                    val call = VanSamparkRepository.startCall(
                        context = context,
                        roomId = room.id,
                        callerId = currentUid,
                        callerName = currentName,
                        callerPhone = currentPhone,
                        receiverId = targetId,
                        receiverName = title,
                        receiverPhone = phone,
                        type = if (isVideo) VanSamparkCall.TYPE_VIDEO else VanSamparkCall.TYPE_AUDIO
                    )
                    onStartInAppCall(call)
                }
            }
        )
    }
}

@Composable
private fun ChatBubbleItem(
    msg: ChatMessage,
    isMine: Boolean,
    showSenderName: Boolean,
    isPlaying: Boolean,
    onTogglePlayVoice: () -> Unit,
    onOpenLocation: () -> Unit,
    onOpenMedia: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (isMine) 14.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 14.dp
            ),
            color = if (isMine) VsSentBubble else Color.White,
            border = if (isMine) BorderStroke(1.dp, VsLightGreen.copy(alpha = 0.2f)) else BorderStroke(1.dp, VsBorder),
            modifier = Modifier.widthIn(max = 285.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (showSenderName && msg.senderName.isNotBlank()) {
                    Text(
                        text = msg.senderName,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = VsLightGreen
                    )
                }

                when (msg.type) {
                    ChatMessage.TYPE_IMAGE -> {
                        AsyncImage(
                            model = msg.mediaUrl,
                            contentDescription = "ફોટો સંદેશ",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenMedia)
                        )
                    }
                    ChatMessage.TYPE_LOCATION -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(VsAlabaster)
                                .clickable(onClick = onOpenLocation)
                                .padding(10.dp)
                        ) {
                            Icon(Icons.Filled.LocationOn, contentDescription = null, tint = Color(0xFFB45309))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "લાઈવ GPS લોકેશન",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = VsDeepGreen
                                )
                                Text(
                                    text = String.format("%.5f, %.5f", msg.latitude, msg.longitude),
                                    fontSize = 11.sp,
                                    color = VsMuted
                                )
                            }
                        }
                    }
                    ChatMessage.TYPE_DOCUMENT -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(VsAlabaster)
                                .clickable(onClick = onOpenMedia)
                                .padding(10.dp)
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, tint = Color(0xFF1D4ED8))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = msg.fileName.ifBlank { "ડોક્યુમેન્ટ" },
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = VsDeepGreen,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    ChatMessage.TYPE_VOICE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(VsAlabaster)
                                .clickable(onClick = onTogglePlayVoice)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.StopCircle else Icons.Filled.PlayCircle,
                                contentDescription = "વોઈસ નોટ",
                                tint = VsDeepGreen,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "વોઈસ નોટ • ${VanSamparkTimeFormat.formatDuration(msg.voiceDurationSec)}",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = VsDeepGreen
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = msg.text,
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 13.5.sp,
                            color = VsDeepGreen
                        )
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = VanSamparkTimeFormat.formatHHmm(msg.createdAtMillis),
                        fontSize = 10.sp,
                        color = VsMuted
                    )
                    if (isMine) {
                        val isReadByOther = msg.readBy.size > 1
                        Icon(
                            imageVector = if (isReadByOther) Icons.Filled.DoneAll else Icons.Filled.Done,
                            contentDescription = null,
                            tint = if (isReadByOther) VsLightGreen else VsMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}
