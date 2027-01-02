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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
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

private val WaWallpaper = Color(0xFFEFEAE2)
private val WaSentBubble = Color(0xFFD9FDD3)
private val WaMetaGray = Color(0xFF667781)
private val WaTextDark = Color(0xFF111B21)
private val WaTickBlue = Color(0xFF53BDEB)
private val WaOnlineGreen = Color(0xFF25D366)
private val WaSystemBadge = Color(0xFFFFF8E1)

private val QUICK_EMOJIS = listOf("🙏", "👍", "✅", "😊", "🚨", "🌲", "🦁", "📍", "📷", "📞", "⚠️", "🫡")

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

    val remoteMessages by remember(room.id) {
        VanSamparkRepository.observeMessages(context, room.id)
    }.collectAsStateWithLifecycle(initialValue = VanSamparkRepository.loadCachedMessages(context, room.id))

    // Optimistic local echo so sent messages appear instantly even on weak/offline forest networks
    val localEcho = remember(room.id) { mutableStateListOf<ChatMessage>() }
    val messages by remember(remoteMessages) {
        derivedStateOf {
            val merged = linkedMapOf<String, ChatMessage>()
            remoteMessages.forEach { merged[it.id] = it }
            localEcho.forEach { if (!merged.containsKey(it.id)) merged[it.id] = it }
            merged.values.sortedBy { it.createdAtMillis }
        }
    }

    var draft by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showAttachDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var callDialogMode by remember { mutableStateOf<Boolean?>(null) } // null, false=audio, true=video
    var isRecording by remember { mutableStateOf(false) }
    var recordSec by remember { mutableIntStateOf(0) }
    var playingMsgId by remember { mutableStateOf<String?>(null) }
    var isUploading by remember { mutableStateOf(false) }

    BackHandler {
        if (showEmojiBar) showEmojiBar = false else onBack()
    }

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

    fun dispatchMessage(msg: ChatMessage) {
        val now = if (msg.createdAtMillis > 0L) msg.createdAtMillis else System.currentTimeMillis()
        val withTime = msg.copy(
            createdAtMillis = now,
            readBy = if (msg.readBy.isEmpty()) listOf(currentUid) else msg.readBy
        )
        localEcho.add(withTime)
        scope.launch {
            VanSamparkRepository.sendMessage(
                context = context,
                room = room,
                message = withTime
            )
        }
    }

    fun sendMedia(uri: Uri, type: String, fileName: String) {
        isUploading = true
        scope.launch {
            val remoteUrl = VanSamparkRepository.uploadMediaFile(context, room.id, uri, fileName)
            dispatchMessage(
                ChatMessage(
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
                dispatchMessage(
                    ChatMessage(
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

    val requestLocation: () -> Unit = {
        val hasLoc = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasLoc) fetchAndSendLocation() else locPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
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
            .background(WaWallpaper)
            .imePadding()
    ) {
        // Deep Dark Forest Green (#143627) Chat Header + 2dp Gold Accent (#B58D31)
        Surface(color = VsDeepGreen, shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("vs_chat_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "પાછા જાઓ", tint = Color.White)
                    }
                    Box(modifier = Modifier.size(40.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(VsLightGreen)
                                .border(1.dp, VsGold, CircleShape)
                        ) {
                            Text(
                                text = if (room.isGroup) room.iconEmoji else (title.firstOrNull()?.uppercase() ?: "વ"),
                                color = Color.White,
                                fontSize = if (room.isGroup) 18.sp else 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (!room.isGroup && peerStaff?.isOnline == true) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(WaOnlineGreen)
                                    .border(1.8.dp, VsDeepGreen, CircleShape)
                            )
                        }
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
                            color = Color(0xFFEBE4D0),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { callDialogMode = true }, modifier = Modifier.testTag("vs_chat_video_call_btn")) {
                        Icon(Icons.Filled.Videocam, contentDescription = "વીડિયો કોલ", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    IconButton(onClick = { callDialogMode = false }, modifier = Modifier.testTag("vs_chat_audio_call_btn")) {
                        Icon(Icons.Filled.Call, contentDescription = "ઓડિયો કોલ", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.testTag("vs_chat_menu_btn")) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "વધુ વિકલ્પો", tint = Color.White)
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            if (!room.isGroup && peerStaff?.phone?.isNotBlank() == true) {
                                DropdownMenuItem(
                                    text = { Text("સીધો મોબાઈલ કોલ", fontFamily = NotoSansGujaratiFontFamily) },
                                    leadingIcon = { Icon(Icons.Filled.PhoneInTalk, contentDescription = null, tint = VsDeepGreen) },
                                    onClick = {
                                        showOverflowMenu = false
                                        dialPhoneOffline(context, peerStaff.phone, onShowMessage)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("ફોટો મોકલો", fontFamily = NotoSansGujaratiFontFamily) },
                                leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null, tint = VsDeepGreen) },
                                onClick = {
                                    showOverflowMenu = false
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("GPS લોકેશન મોકલો", fontFamily = NotoSansGujaratiFontFamily) },
                                leadingIcon = { Icon(Icons.Filled.LocationOn, contentDescription = null, tint = VsGold) },
                                onClick = {
                                    showOverflowMenu = false
                                    requestLocation()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("PDF / ડોક્યુમેન્ટ", fontFamily = NotoSansGujaratiFontFamily) },
                                leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null, tint = VsLightGreen) },
                                onClick = {
                                    showOverflowMenu = false
                                    docPicker.launch(arrayOf("application/pdf", "application/*", "image/*"))
                                }
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 2.dp, color = VsGold)
            }
        }

        // Messages list on #EFEAE2 WhatsApp beige wallpaper
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(WaWallpaper),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = WaSystemBadge,
                            shadowElevation = 0.5.dp
                        ) {
                            Text(
                                text = "🔒 ગુજરાત વન વિભાગ • સુરક્ષિત ઓફિશિયલ સંદેશ",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 12.sp,
                                color = Color(0xFF5D4C1E),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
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
            LinearProgressIndicator(color = VsDeepGreen, modifier = Modifier.fillMaxWidth())
        }

        if (isRecording) {
            Surface(color = VsCallRed.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "● વોઈસ રેકોર્ડિંગ... ${VanSamparkTimeFormat.formatDuration(recordSec)}",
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

        // Quick emoji strip when toggled
        AnimatedVisibility(visible = showEmojiBar) {
            Surface(color = Color.White, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    QUICK_EMOJIS.forEach { emoji ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { draft += emoji }
                        ) {
                            Text(text = emoji, fontSize = 22.sp)
                        }
                    }
                }
            }
        }

        // WhatsApp-style Bottom Composer Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(WaWallpaper)
                .navigationBarsPadding()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Rounded White Pill Input Container
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color.White,
                shadowElevation = 1.dp,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { showEmojiBar = !showEmojiBar },
                        modifier = Modifier.testTag("vs_chat_emoji_btn")
                    ) {
                        Icon(
                            imageVector = if (showEmojiBar) Icons.Filled.Keyboard else Icons.Outlined.SentimentSatisfied,
                            contentDescription = "ઈમોજી",
                            tint = WaMetaGray,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (draft.isEmpty()) {
                            Text(
                                text = "મેસેજ લખો...",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 15.sp,
                                color = WaMetaGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            maxLines = 4,
                            textStyle = TextStyle(
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 15.sp,
                                color = WaTextDark
                            ),
                            cursorBrush = SolidColor(VsDeepGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vs_chat_input")
                        )
                    }

                    IconButton(
                        onClick = { showAttachDialog = true },
                        modifier = Modifier.testTag("vs_chat_attach_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AttachFile,
                            contentDescription = "ફાઈલ જોડો",
                            tint = WaMetaGray,
                            modifier = Modifier
                                .size(22.dp)
                                .rotate(45f)
                        )
                    }

                    if (draft.isBlank()) {
                        IconButton(
                            onClick = onOpenGpsCamera,
                            modifier = Modifier.testTag("vs_chat_camera_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = "GPS કેમેરો",
                                tint = WaMetaGray,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Circular Dark Forest Green (#143627) Mic / Send Button
            FilledIconButton(
                onClick = {
                    if (draft.isNotBlank()) {
                        val text = draft.trim()
                        draft = ""
                        showEmojiBar = false
                        dispatchMessage(
                            ChatMessage(
                                id = UUID.randomUUID().toString(),
                                roomId = room.id,
                                senderId = currentUid,
                                senderName = currentName,
                                text = text,
                                type = ChatMessage.TYPE_TEXT
                            )
                        )
                    } else if (isRecording) {
                        isRecording = false
                        val recorded = voiceHelper.stopRecording()
                        if (recorded != null) {
                            val (file, secs) = recorded
                            isUploading = true
                            scope.launch {
                                val url = VanSamparkRepository.uploadMediaFile(
                                    context, room.id, Uri.fromFile(file), file.name
                                )
                                dispatchMessage(
                                    ChatMessage(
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
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (isRecording) VsCallRed else VsDeepGreen,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag(if (draft.isNotBlank()) "vs_chat_send_btn" else "vs_chat_mic_btn")
            ) {
                Icon(
                    imageVector = when {
                        draft.isNotBlank() -> Icons.AutoMirrored.Filled.Send
                        isRecording -> Icons.Filled.Stop
                        else -> Icons.Filled.Mic
                    },
                    contentDescription = when {
                        draft.isNotBlank() -> "મોકલો"
                        isRecording -> "બંધ કરો અને મોકલો"
                        else -> "વોઈસ નોટ"
                    },
                    modifier = Modifier.size(22.dp)
                )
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
            onSendLocation = requestLocation,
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
                topStart = if (isMine) 12.dp else 4.dp,
                topEnd = if (isMine) 4.dp else 12.dp,
                bottomStart = 12.dp,
                bottomEnd = 12.dp
            ),
            color = if (isMine) WaSentBubble else Color.White,
            shadowElevation = 0.6.dp,
            modifier = Modifier.widthIn(max = 290.dp)
        ) {
            Column(
                modifier = Modifier.padding(start = 10.dp, end = 9.dp, top = 7.dp, bottom = 5.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (showSenderName && msg.senderName.isNotBlank()) {
                    Text(
                        text = msg.senderName,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.5.sp,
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
                                .height(170.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenMedia)
                        )
                    }
                    ChatMessage.TYPE_LOCATION -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isMine) Color(0xFFC8F3C0) else Color(0xFFF3F4F6))
                                .clickable(onClick = onOpenLocation)
                                .padding(10.dp)
                        ) {
                            Icon(Icons.Filled.LocationOn, contentDescription = null, tint = Color(0xFFB45309))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "લાઈવ GPS લોકેશન",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = WaTextDark
                                )
                                Text(
                                    text = String.format("%.5f, %.5f", msg.latitude, msg.longitude),
                                    fontSize = 11.sp,
                                    color = WaMetaGray
                                )
                            }
                        }
                    }
                    ChatMessage.TYPE_DOCUMENT -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isMine) Color(0xFFC8F3C0) else Color(0xFFF3F4F6))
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
                                color = WaTextDark,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    ChatMessage.TYPE_VOICE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isMine) Color(0xFFC8F3C0) else Color(0xFFF3F4F6))
                                .clickable(onClick = onTogglePlayVoice)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.StopCircle else Icons.Filled.PlayCircle,
                                contentDescription = "વોઈસ નોટ",
                                tint = VsDeepGreen,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "વોઈસ નોટ • ${VanSamparkTimeFormat.formatDuration(msg.voiceDurationSec)}",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WaTextDark
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = msg.text,
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 14.5.sp,
                            color = WaTextDark,
                            lineHeight = 20.sp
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
                        fontSize = 10.5.sp,
                        color = WaMetaGray
                    )
                    if (isMine) {
                        val isReadByOther = msg.readBy.size > 1
                        Icon(
                            imageVector = Icons.Filled.DoneAll,
                            contentDescription = if (isReadByOther) "વાંચેલ" else "મોકલાયેલ",
                            tint = if (isReadByOther) WaTickBlue else WaMetaGray,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
