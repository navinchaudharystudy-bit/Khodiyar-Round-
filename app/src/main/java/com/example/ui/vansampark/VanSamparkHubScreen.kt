package com.example.ui.vansampark

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.EmployeeEntity
import com.example.data.model.UserAccessRecord
import com.example.data.preferences.OfficerSession
import com.example.data.vansampark.*
import com.example.ui.theme.NotoSansGujaratiFontFamily
import kotlinx.coroutines.launch

private val WaListDivider = Color(0xFFECEFEF)
private val WaNameDark = Color(0xFF111B21)
private val WaSubtitleGray = Color(0xFF667781)
private val WaOnlineGreen = Color(0xFF25D366)
private val WaUnreadGreen = Color(0xFF1B8A5A)
private val WaAvatarBg = Color(0xFFE7F2EC)

@Composable
fun VanSamparkHubScreen(
    session: OfficerSession,
    currentUserId: String,
    accessUsers: List<UserAccessRecord>,
    employees: List<EmployeeEntity>,
    onBack: () -> Unit,
    onOpenGpsCamera: () -> Unit,
    onStartInAppCall: (VanSamparkCall) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentName = remember(session) { session.displayName.ifBlank { "વન સ્ટાફ" } }
    val currentPhone = remember(session) { session.mobileNumber }

    var activeTab by remember { mutableIntStateOf(0) } // 0 = ચેટ્સ, 1 = સ્ટાફ / કોલ
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showCreateGroup by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var selectedRoom by remember { mutableStateOf<ChatRoom?>(null) }
    var quickCallTarget by remember { mutableStateOf<Pair<VanSamparkStaff, Boolean>?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(currentUserId, currentName, refreshTick) {
        VanSamparkRepository.ensureOfficialGroupExists(context, currentUserId, currentName)
    }

    val rooms by remember(currentUserId, refreshTick) {
        VanSamparkRepository.observeRooms(context, currentUserId)
    }.collectAsStateWithLifecycle(initialValue = VanSamparkRepository.loadCachedRooms(context))

    val fsUsers by remember(refreshTick) {
        VanSamparkRepository.observeUsers(context)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val staffList = remember(fsUsers, accessUsers, employees, currentUserId) {
        VanSamparkRepository.mergeStaffDirectory(fsUsers, accessUsers, employees, currentUserId)
    }

    // If a chat room is open, show the real-time WhatsApp-style chat screen
    selectedRoom?.let { activeRoom ->
        val peer = remember(activeRoom, staffList, currentUserId) {
            val pid = activeRoom.peerUid(currentUserId)
            staffList.firstOrNull { it.uid == pid }
        }
        VanSamparkChatRoomScreen(
            room = activeRoom,
            currentUid = currentUserId,
            currentName = currentName,
            currentPhone = currentPhone,
            peerStaff = peer,
            onBack = {
                selectedRoom = null
                refreshTick += 1
            },
            onOpenGpsCamera = onOpenGpsCamera,
            onStartInAppCall = onStartInAppCall,
            onShowMessage = onShowMessage
        )
        return
    }

    BackHandler(enabled = showSearch) {
        showSearch = false
        searchQuery = ""
    }

    val filteredRooms = remember(rooms, searchQuery, currentUserId) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) rooms else rooms.filter {
            it.displayTitle(currentUserId).lowercase().contains(q) ||
                it.lastMessage.lowercase().contains(q)
        }
    }

    val filteredStaff = remember(staffList, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) staffList else staffList.filter {
            it.displayName.lowercase().contains(q) ||
                it.rank.lowercase().contains(q) ||
                it.beat.lowercase().contains(q) ||
                it.phone.contains(q)
        }
    }

    val openDirectChat: (VanSamparkStaff) -> Unit = { staff ->
        scope.launch {
            selectedRoom = VanSamparkRepository.getOrCreateDirectRoom(
                context = context,
                currentUid = currentUserId,
                currentName = currentName,
                peer = staff
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Deep Dark Forest Green (#143627) Header + WhatsApp Tab Strip + 2dp Gold Border (#B58D31)
            Surface(
                color = VsDeepGreen,
                shadowElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("van_sampark_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "પાછા જાઓ",
                                tint = Color.White
                            )
                        }
                        Spacer(Modifier.width(2.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "વન સંપર્ક",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "ખોડિયાર રાઉન્ડ • ગુજરાત વન વિભાગ",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFFEBE4D0),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                showSearch = !showSearch
                                if (!showSearch) searchQuery = ""
                            },
                            modifier = Modifier.testTag("vs_search_toggle_btn")
                        ) {
                            Icon(
                                imageVector = if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = "શોધો",
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = { showCreateGroup = true },
                            modifier = Modifier.testTag("vs_header_new_group_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GroupAdd,
                                contentDescription = "નવું ગ્રુપ",
                                tint = Color.White
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.testTag("vs_header_menu_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "વધુ વિકલ્પો",
                                    tint = Color.White
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "નવું ઓફિશિયલ ગ્રુપ",
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontSize = 14.sp
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = VsDeepGreen)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showCreateGroup = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "સ્ટાફ શોધો",
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontSize = 14.sp
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Filled.PersonSearch, contentDescription = null, tint = VsDeepGreen)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        activeTab = 1
                                        showSearch = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "ચેટ્સ રિફ્રેશ કરો",
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontSize = 14.sp
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = VsDeepGreen)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        refreshTick += 1
                                        onShowMessage("ચેટ અને સ્ટાફ યાદી રિફ્રેશ થઈ.")
                                    }
                                )
                            }
                        }
                    }

                    // Flush WhatsApp-style Tabs Strip: ચેટ્સ (N) | સ્ટાફ / કોલ (N)
                    Row(modifier = Modifier.fillMaxWidth()) {
                        WhatsAppHeaderTab(
                            label = "ચેટ્સ (${rooms.size})",
                            selected = activeTab == 0,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vs_tab_chats"),
                            onClick = { activeTab = 0 }
                        )
                        WhatsAppHeaderTab(
                            label = "સ્ટાફ / કોલ (${staffList.size})",
                            selected = activeTab == 1,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vs_tab_staff"),
                            onClick = { activeTab = 1 }
                        )
                    }
                    // Crisp 2dp Heritage Gold accent line below header + tab strip
                    HorizontalDivider(thickness = 2.dp, color = VsGold)
                }
            }

            if (showSearch) {
                Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    text = if (activeTab == 0) "ચેટ અથવા ગ્રુપ શોધો..." else "નામ, હોદ્દો અથવા બીટ શોધો...",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 13.5.sp,
                                    color = WaSubtitleGray
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Filled.Search, contentDescription = null, tint = VsDeepGreen)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Filled.Clear, contentDescription = "સાફ કરો", tint = WaSubtitleGray)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = VsDeepGreen,
                                unfocusedBorderColor = WaListDivider,
                                focusedContainerColor = Color(0xFFF4F6F6),
                                unfocusedContainerColor = Color(0xFFF4F6F6)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("vs_search_input")
                        )
                        HorizontalDivider(thickness = 0.8.dp, color = WaListDivider)
                    }
                }
            }

            // Pure white continuous WhatsApp-style list
            if (activeTab == 0) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.White),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    if (filteredRooms.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 48.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Forum,
                                    contentDescription = null,
                                    tint = WaSubtitleGray.copy(alpha = 0.55f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = if (searchQuery.isBlank()) "હજી કોઈ ચેટ નથી. નવી ચેટ શરૂ કરવા નીચે + બટન દબાવો." else "આ શોધ માટે કોઈ ચેટ મળી નથી.",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 13.5.sp,
                                    color = WaSubtitleGray,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        items(filteredRooms, key = { it.id }) { room ->
                            val peer = if (room.isGroup) null else {
                                val pid = room.peerUid(currentUserId)
                                staffList.firstOrNull { it.uid == pid }
                            }
                            ChatRoomListRow(
                                room = room,
                                currentUid = currentUserId,
                                isPeerOnline = peer?.isOnline == true,
                                onClick = { selectedRoom = room }
                            )
                            HorizontalDivider(
                                thickness = 0.8.dp,
                                color = WaListDivider,
                                modifier = Modifier.padding(start = 76.dp, end = 14.dp)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.White),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    if (filteredStaff.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "હાલ કોઈ સ્ટાફ સભ્ય ઉપલબ્ધ નથી.",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 14.sp,
                                    color = WaSubtitleGray,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        items(filteredStaff, key = { it.uid }) { staff ->
                            StaffDirectoryRow(
                                staff = staff,
                                onMessage = { openDirectChat(staff) },
                                onAudioCall = { quickCallTarget = staff to false },
                                onVideoCall = { quickCallTarget = staff to true }
                            )
                            HorizontalDivider(
                                thickness = 0.8.dp,
                                color = WaListDivider,
                                modifier = Modifier.padding(start = 76.dp, end = 14.dp)
                            )
                        }
                    }
                }
            }
        }

        // Circular Deep Forest Green (#143627) WhatsApp FAB
        FloatingActionButton(
            onClick = {
                if (activeTab == 0) {
                    activeTab = 1
                } else {
                    showCreateGroup = true
                }
            },
            shape = CircleShape,
            containerColor = VsDeepGreen,
            contentColor = Color.White,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 18.dp)
                .size(56.dp)
                .testTag(if (activeTab == 0) "vs_fab_new_chat" else "vs_fab_new_group")
        ) {
            Icon(
                imageVector = if (activeTab == 0) Icons.AutoMirrored.Outlined.Chat else Icons.Filled.GroupAdd,
                contentDescription = if (activeTab == 0) "નવી ચેટ" else "નવું ગ્રુપ બનાવો",
                modifier = Modifier.size(25.dp)
            )
        }
    }

    if (showCreateGroup) {
        CreateGroupDialog(
            staffList = staffList,
            onDismiss = { showCreateGroup = false },
            onCreate = { gName, emoji, members ->
                showCreateGroup = false
                scope.launch {
                    val created = VanSamparkRepository.createGroupRoom(
                        context, currentUserId, currentName, gName, emoji, members
                    )
                    onShowMessage("✓ ગ્રુપ \"$gName\" બની ગયું.")
                    selectedRoom = created
                }
            }
        )
    }

    quickCallTarget?.let { (staff, isVideo) ->
        CallModeChooserDialog(
            targetName = staff.displayName,
            targetPhone = staff.phone,
            isVideo = isVideo,
            onDismiss = { quickCallTarget = null },
            onDirectMobileCall = {
                quickCallTarget = null
                dialPhoneOffline(context, staff.phone, onShowMessage)
            },
            onInAppVoipCall = {
                quickCallTarget = null
                scope.launch {
                    val roomId = ChatRoom.directRoomId(currentUserId, staff.uid)
                    val call = VanSamparkRepository.startCall(
                        context = context,
                        roomId = roomId,
                        callerId = currentUserId,
                        callerName = currentName,
                        callerPhone = currentPhone,
                        receiverId = staff.uid,
                        receiverName = staff.displayName,
                        receiverPhone = staff.phone,
                        type = if (isVideo) VanSamparkCall.TYPE_VIDEO else VanSamparkCall.TYPE_AUDIO
                    )
                    onStartInAppCall(call)
                }
            }
        )
    }
}

@Composable
private fun WhatsAppHeaderTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            fontFamily = NotoSansGujaratiFontFamily,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(if (selected) Color.White else Color.Transparent)
        )
    }
}

@Composable
private fun ChatRoomListRow(
    room: ChatRoom,
    currentUid: String,
    isPeerOnline: Boolean,
    onClick: () -> Unit
) {
    val title = room.displayTitle(currentUid)
    val unread = room.unreadFor(currentUid)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .testTag("vs_room_row_${room.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(48.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (room.isGroup) VsDeepGreen else WaAvatarBg)
                    .border(
                        width = if (room.isGroup) 1.dp else 0.5.dp,
                        color = if (room.isGroup) VsGold else WaListDivider,
                        shape = CircleShape
                    )
            ) {
                Text(
                    text = if (room.isGroup) room.iconEmoji else (title.firstOrNull()?.uppercase() ?: "વ"),
                    fontSize = if (room.isGroup) 21.sp else 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (room.isGroup) Color.White else VsDeepGreen
                )
            }
            if (!room.isGroup && isPeerOnline) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(13.dp)
                        .clip(CircleShape)
                        .background(WaOnlineGreen)
                        .border(2.dp, Color.White, CircleShape)
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WaNameDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (room.lastMessageTimeMillis > 0L) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = VanSamparkTimeFormat.formatHHmm(room.lastMessageTimeMillis),
                        fontSize = 11.5.sp,
                        color = if (unread > 0) WaUnreadGreen else WaSubtitleGray,
                        fontWeight = if (unread > 0) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = room.lastMessage.ifBlank { "નવો સંદેશ મોકલો..." },
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 13.sp,
                    color = WaSubtitleGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (unread > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .heightIn(min = 20.dp)
                            .widthIn(min = 20.dp)
                            .clip(CircleShape)
                            .background(WaUnreadGreen)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = if (unread > 99) "99+" else unread.toString(),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffDirectoryRow(
    staff: VanSamparkStaff,
    onMessage: () -> Unit,
    onAudioCall: () -> Unit,
    onVideoCall: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .clickable(onClick = onMessage)
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("vs_staff_row_${staff.uid}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(48.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(WaAvatarBg)
                    .border(0.5.dp, WaListDivider, CircleShape)
            ) {
                Text(
                    text = staff.displayName.firstOrNull()?.uppercase() ?: "વ",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = VsDeepGreen
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(if (staff.isOnline) WaOnlineGreen else Color(0xFFB4BCC2))
                    .border(2.dp, Color.White, CircleShape)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = staff.displayName,
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = WaNameDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${staff.rank} • ${staff.beat}",
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 13.sp,
                color = if (staff.isOnline) WaUnreadGreen else WaSubtitleGray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onMessage,
            modifier = Modifier.testTag("vs_staff_chat_${staff.uid}")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Chat,
                contentDescription = "પર્સનલ ચેટ",
                tint = VsDeepGreen,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(
            onClick = onAudioCall,
            modifier = Modifier.testTag("vs_staff_call_${staff.uid}")
        ) {
            Icon(
                imageVector = Icons.Filled.Call,
                contentDescription = "ઓડિયો કોલ",
                tint = VsLightGreen,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(
            onClick = onVideoCall,
            modifier = Modifier.testTag("vs_staff_video_${staff.uid}")
        ) {
            Icon(
                imageVector = Icons.Filled.Videocam,
                contentDescription = "વીડિયો કોલ",
                tint = VsGold,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}
