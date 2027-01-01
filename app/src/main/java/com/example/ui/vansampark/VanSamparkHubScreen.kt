package com.example.ui.vansampark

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
import androidx.compose.ui.text.font.FontWeight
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
    var selectedRoom by remember { mutableStateOf<ChatRoom?>(null) }
    var quickCallTarget by remember { mutableStateOf<Pair<VanSamparkStaff, Boolean>?>(null) }

    LaunchedEffect(currentUserId, currentName) {
        VanSamparkRepository.ensureOfficialGroupExists(context, currentUserId, currentName)
    }

    val rooms by remember(currentUserId) {
        VanSamparkRepository.observeRooms(context, currentUserId)
    }.collectAsStateWithLifecycle(initialValue = VanSamparkRepository.loadCachedRooms(context))

    val fsUsers by remember {
        VanSamparkRepository.observeUsers(context)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val staffList = remember(fsUsers, accessUsers, employees, currentUserId) {
        VanSamparkRepository.mergeStaffDirectory(fsUsers, accessUsers, employees, currentUserId)
    }

    // If a chat room is open, show the real-time chat screen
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
            onBack = { selectedRoom = null },
            onOpenGpsCamera = onOpenGpsCamera,
            onStartInAppCall = onStartInAppCall,
            onShowMessage = onShowMessage
        )
        return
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
                it.beat.lowercase().contains(q)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VsAlabaster)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Unified #3E7A5D Header with 2dp #B58D31 bottom accent line
            Surface(color = VsLightGreen, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable(onClick = onBack)
                                .testTag("van_sampark_back_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "પાછા જાઓ", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "વન સંપર્ક",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 17.sp,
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
                                color = Color(0xFFF0EAD6),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { showSearch = !showSearch; if (!showSearch) searchQuery = "" },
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
                            Icon(Icons.Filled.GroupAdd, contentDescription = "નવું ગ્રુપ", tint = Color.White)
                        }
                    }
                    HorizontalDivider(thickness = 2.dp, color = VsGold)
                }
            }

            if (showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ચેટ અથવા સ્ટાફ શોધો...", fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = VsLightGreen) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = VsLightGreen,
                        unfocusedBorderColor = VsBorder,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }

            // Segmented Dual Tabs (ચેટ્સ | સ્ટાફ / કોલ)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .border(1.dp, VsBorder, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                VsSegmentTab(
                    label = "ચેટ્સ (${rooms.size})",
                    selected = activeTab == 0,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vs_tab_chats"),
                    onClick = { activeTab = 0 }
                )
                VsSegmentTab(
                    label = "સ્ટાફ / કોલ (${staffList.size})",
                    selected = activeTab == 1,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vs_tab_staff"),
                    onClick = { activeTab = 1 }
                )
            }

            if (activeTab == 0) {
                // Tab 1: Chats & Groups
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredRooms, key = { it.id }) { room ->
                        ChatRoomListRow(
                            room = room,
                            currentUid = currentUserId,
                            onClick = { selectedRoom = room }
                        )
                    }
                }
            } else {
                // Tab 2: Staff Directory & Quick Call
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filteredStaff.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, VsBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "હાલ કોઈ સ્ટાફ સભ્ય ઉપલબ્ધ નથી.",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 13.5.sp,
                                    color = VsMuted,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(filteredStaff, key = { it.uid }) { staff ->
                            StaffDirectoryRow(
                                staff = staff,
                                onMessage = {
                                    scope.launch {
                                        selectedRoom = VanSamparkRepository.getOrCreateDirectRoom(
                                            context, currentUserId, currentName, staff
                                        )
                                    }
                                },
                                onAudioCall = { quickCallTarget = staff to false },
                                onVideoCall = { quickCallTarget = staff to true }
                            )
                        }
                    }
                }
            }
        }

        // Floating "+ નવું ગ્રુપ બનાવો" button on Chats tab
        if (activeTab == 0) {
            ExtendedFloatingActionButton(
                onClick = { showCreateGroup = true },
                containerColor = VsDeepGreen,
                contentColor = Color.White,
                icon = { Icon(Icons.Filled.GroupAdd, contentDescription = null) },
                text = { Text("નવું ગ્રુપ બનાવો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("vs_fab_new_group")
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
private fun VsSegmentTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) VsDeepGreen else Color.Transparent,
        modifier = modifier
            .heightIn(min = 44.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = label,
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) Color.White else VsDeepGreen,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChatRoomListRow(
    room: ChatRoom,
    currentUid: String,
    onClick: () -> Unit
) {
    val title = room.displayTitle(currentUid)
    val unread = room.unreadFor(currentUid)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, VsBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("vs_room_row_${room.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(if (room.isGroup) VsDeepGreen else VsLightGreen.copy(alpha = 0.16f))
                    .border(1.dp, if (room.isGroup) VsGold else VsLightGreen.copy(alpha = 0.35f), CircleShape)
            ) {
                Text(
                    text = if (room.isGroup) room.iconEmoji else (title.firstOrNull()?.uppercase() ?: "વ"),
                    fontSize = if (room.isGroup) 20.sp else 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (room.isGroup) Color.White else VsDeepGreen
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = VsDeepGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = room.lastMessage.ifBlank { "નવો સંદેશ મોકલો..." },
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 12.sp,
                    color = VsMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (room.lastMessageTimeMillis > 0L) {
                    Text(
                        text = VanSamparkTimeFormat.formatHHmm(room.lastMessageTimeMillis),
                        fontSize = 11.sp,
                        color = if (unread > 0) VsLightGreen else VsMuted,
                        fontWeight = if (unread > 0) FontWeight.Bold else FontWeight.Normal
                    )
                }
                if (unread > 0) {
                    Surface(shape = CircleShape, color = VsCallRed) {
                        Text(
                            text = if (unread > 99) "99+" else unread.toString(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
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
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, VsBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vs_staff_row_${staff.uid}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(44.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(VsLightGreen.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = staff.displayName.firstOrNull()?.uppercase() ?: "વ",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = VsDeepGreen
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (staff.isOnline) Color(0xFF16A34A) else Color(0xFF9CA3AF))
                        .border(2.dp, Color.White, CircleShape)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = staff.displayName,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = VsDeepGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${staff.rank} • ${staff.beat}",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 11.5.sp,
                    color = VsMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = VanSamparkTimeFormat.formatLastSeen(staff.lastSeenMillis, staff.isOnline),
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 10.5.sp,
                    color = if (staff.isOnline) Color(0xFF15803D) else VsMuted
                )
            }
            IconButton(onClick = onMessage) {
                Icon(Icons.Filled.Chat, contentDescription = "મેસેજ", tint = VsDeepGreen, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onAudioCall) {
                Icon(Icons.Filled.Call, contentDescription = "ઓડિયો કોલ", tint = VsLightGreen, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onVideoCall) {
                Icon(Icons.Filled.Videocam, contentDescription = "વીડિયો કોલ", tint = VsGold, modifier = Modifier.size(20.dp))
            }
        }
    }
}
