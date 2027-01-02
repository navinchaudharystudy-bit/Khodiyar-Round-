package com.example.ui.ai

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.OfficerSession
import com.example.ui.sarthi.SarthiAiScreen
import com.example.ui.sarthi.SarthiPalette
import com.example.ui.theme.NotoSansGujaratiFontFamily

enum class NavinAiUnifiedTab {
    GENERAL_CHAT, // સામાન્ય ચેટ (LEFT tab — DEFAULT ACTIVE on open in #00441B)
    SMART_AGENT   // સ્માર્ટ એજન્ટ (RIGHT tab — switches to Welcome Card + 2x2 Quick Grid)
}

/**
 * Unified Navin AI entry point matching the official Gujarat Forest Department screenshots:
 * - Official Deep Forest Green top header bar with Ashoka & GFD lion emblems
 * - Scenic Navin AI hero banner (silhouettes shown inside સ્માર્ટ એજન્ટ view)
 * - Clean white pill segmented switch: LEFT = "સામાન્ય ચેટ" (default active #00441B) | RIGHT = "સ્માર્ટ એજન્ટ"
 * - Merged chat history drawer preserving BOTH `sarthi_ai_chats` and Smart Agent sessions
 */
@Composable
fun NavinAiUnifiedHub(
    currentUserId: String,
    isLocalMode: Boolean,
    session: OfficerSession,
    navinAiMessages: List<NavinAiMessage>,
    isNavinAiSending: Boolean,
    todayStatsHint: String,
    fieldSummaryHint: String,
    onBackToHome: () -> Unit,
    onSendMessage: (
        text: String,
        photoPath: String,
        bitmap: Bitmap?,
        pdfBase64: String?,
        pdfDisplayName: String
    ) -> Unit,
    onClearChat: () -> Unit,
    onRestoreMessages: (List<NavinAiMessage>) -> Unit,
    onAgentExchange: (userCommand: String, confirmationReply: String) -> Unit,
    onNavigateFromAgent: (routeKey: String) -> Unit,
    onSaveReplyToDiary: (String) -> Unit,
    onAddTaskFromAgent: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenSettings: () -> Unit,
    actionContext: NavinAiActionContext = NavinAiActionContext(
        session = session,
        currentUserId = currentUserId
    )
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(NavinAiUnifiedTab.GENERAL_CHAT) }
    var legacySessions by remember { mutableStateOf<List<NavinAiChatSessionRecord>>(emptyList()) }

    LaunchedEffect(activeTab, navinAiMessages.size) {
        legacySessions = NavinAiChatHistoryStore.loadSessions(context)
    }

    val handleInterceptCommand: (String) -> Boolean = { rawText ->
        val action = NavinAiAgentRouter.detectInstantAction(rawText)
        if (action == null) {
            false
        } else {
            val res = NavinAiNativeExecutor.executeAction(
                context = context,
                action = action,
                actionContext = actionContext,
                onNavigate = onNavigateFromAgent,
                onSaveToDiary = onSaveReplyToDiary,
                onAddTask = onAddTaskFromAgent,
                onShowMessage = onShowMessage
            )
            onAgentExchange(rawText.trim(), res.replyText)
            if (action !is NavinAiAgentAction.Navigate) {
                activeTab = NavinAiUnifiedTab.SMART_AGENT
            }
            true
        }
    }

    SarthiAiScreen(
        currentUserId = currentUserId,
        isLocalMode = isLocalMode,
        fieldSummaryHint = fieldSummaryHint,
        onBack = onBackToHome,
        onShowMessage = onShowMessage,
        headerTitle = "Navin AI",
        welcomeHeadline = "નમસ્તે! હું Navin AI છું",
        showScenicSilhouettes = activeTab == NavinAiUnifiedTab.SMART_AGENT,
        legacyNavinSessions = legacySessions,
        onSelectLegacyNavinSession = { record ->
            onRestoreMessages(record.messages)
            activeTab = NavinAiUnifiedTab.SMART_AGENT
        },
        onDeleteLegacyNavinSession = { sessionId ->
            legacySessions = NavinAiChatHistoryStore.deleteSession(context, sessionId)
        },
        modeSwitchBar = { palette ->
            NavinAiModeSegmentedSwitch(
                palette = palette,
                activeTab = activeTab,
                onSelectTab = { activeTab = it }
            )
        },
        onInterceptCommand = handleInterceptCommand,
        customBody = if (activeTab == NavinAiUnifiedTab.SMART_AGENT) {
            {
                NavinAiChatScreen(
                    session = session,
                    messages = navinAiMessages,
                    isSending = isNavinAiSending,
                    todayStatsHint = todayStatsHint,
                    onSendMessage = onSendMessage,
                    onClearChat = onClearChat,
                    onRestoreMessages = onRestoreMessages,
                    onAgentExchange = onAgentExchange,
                    onNavigateFromAgent = onNavigateFromAgent,
                    onSaveReplyToDiary = onSaveReplyToDiary,
                    onAddTaskFromAgent = onAddTaskFromAgent,
                    onShowMessage = onShowMessage,
                    onOpenSettings = onOpenSettings,
                    showEmbeddedHeader = false,
                    showModeSwitch = false,
                    canvasBg = Color.Transparent,
                    onGlobeClick = {
                        activeTab = NavinAiUnifiedTab.GENERAL_CHAT
                        onShowMessage("વેબ સર્ચ માટે સામાન્ય ચેટ ખોલાઈ ગઈ છે.")
                    },
                    actionContext = actionContext
                )
            }
        } else {
            null
        },
        onCustomBodyBack = {
            onBackToHome()
        },
        onCustomNewChat = if (activeTab == NavinAiUnifiedTab.SMART_AGENT) {
            {
                onClearChat()
                onShowMessage("સ્માર્ટ એજન્ટમાં નવી ચેટ શરૂ થઈ ગઈ.")
            }
        } else {
            null
        }
    )
}

/**
 * Clean white rounded-full pill toggle:
 * - LEFT (DEFAULT ACTIVE): "સામાન્ય ચેટ" (solid Deep Forest Green #00441B, white text/icon)
 * - RIGHT: "સ્માર્ટ એજન્ટ" (white bg, dark green #0D2E1C text/icon; #00441B when active)
 */
@Composable
private fun NavinAiModeSegmentedSwitch(
    palette: SarthiPalette,
    activeTab: NavinAiUnifiedTab,
    onSelectTab: (NavinAiUnifiedTab) -> Unit
) {
    val containerColor = if (palette.isDark) palette.cardSurface else Color.White
    val borderColor = if (palette.isDark) palette.border else Color(0xFFE2E6DE)
    val inactiveTextColor = if (palette.isDark) palette.textPrimary else NavinDeepForestText

    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 6.dp, bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val generalActive = activeTab == NavinAiUnifiedTab.GENERAL_CHAT
            val agentActive = activeTab == NavinAiUnifiedTab.SMART_AGENT

            // LEFT (DEFAULT ACTIVE): સામાન્ય ચેટ
            Surface(
                shape = RoundedCornerShape(50),
                color = if (generalActive) NavinDeepForestActive else Color.Transparent,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable { onSelectTab(NavinAiUnifiedTab.GENERAL_CHAT) }
                    .testTag("navin_mode_general_chat")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = null,
                        tint = if (generalActive) Color.White else inactiveTextColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "સામાન્ય ચેટ",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = if (generalActive) Color.White else inactiveTextColor,
                        maxLines = 1
                    )
                }
            }

            // RIGHT: સ્માર્ટ એજન્ટ
            Surface(
                shape = RoundedCornerShape(50),
                color = if (agentActive) NavinDeepForestActive else Color.Transparent,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable { onSelectTab(NavinAiUnifiedTab.SMART_AGENT) }
                    .testTag("navin_mode_smart_agent")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = if (agentActive) Color.White else inactiveTextColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "સ્માર્ટ એજન્ટ",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = if (agentActive) Color.White else inactiveTextColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
