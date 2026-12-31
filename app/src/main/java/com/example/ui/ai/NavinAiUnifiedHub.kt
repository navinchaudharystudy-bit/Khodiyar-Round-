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
import com.example.ui.sarthi.SarthiForestGreen
import com.example.ui.sarthi.SarthiPalette
import com.example.ui.theme.NotoSansGujaratiFontFamily

enum class NavinAiUnifiedTab {
    SMART_AGENT,  // સ્માર્ટ એજન્ટ (Default active dark green)
    GENERAL_CHAT  // સામાન્ય ચેટ
}

/**
 * Single unified entry point for Navin AI with:
 * - ONE clean minimal white top header
 * - ONE segmented pill toggle directly beneath it ("સ્માર્ટ એજન્ટ" | "સામાન્ય ચેટ")
 * - Clean minimal centered welcome screen in both modes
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
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(NavinAiUnifiedTab.SMART_AGENT) }
    var legacySessions by remember { mutableStateOf<List<NavinAiChatSessionRecord>>(emptyList()) }

    LaunchedEffect(activeTab, navinAiMessages.size) {
        legacySessions = NavinAiChatHistoryStore.loadSessions(context)
    }

    SarthiAiScreen(
        currentUserId = currentUserId,
        isLocalMode = isLocalMode,
        fieldSummaryHint = fieldSummaryHint,
        onBack = onBackToHome,
        onShowMessage = onShowMessage,
        headerTitle = "Navin AI",
        welcomeHeadline = "નમસ્તે! હું Navin AI છું",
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
        customBody = if (activeTab == NavinAiUnifiedTab.SMART_AGENT) {
            { palette ->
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
                    }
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
 * Clean minimal segmented pill toggle below the header:
 *  - Left: "સ્માર્ટ એજન્ટ" (active dark forest green #1B4332, white text)
 *  - Right: "સામાન્ય ચેટ" (soft off-white surface, muted border, dark green text)
 */
@Composable
private fun NavinAiModeSegmentedSwitch(
    palette: SarthiPalette,
    activeTab: NavinAiUnifiedTab,
    onSelectTab: (NavinAiUnifiedTab) -> Unit
) {
    Surface(
        color = palette.headerSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(50),
                color = if (palette.isDark) palette.background else com.example.ui.sarthi.SarthiSwitchTrack.copy(alpha = 0.80f),
                border = BorderStroke(0.8.dp, palette.border.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val agentActive = activeTab == NavinAiUnifiedTab.SMART_AGENT
                    val generalActive = activeTab == NavinAiUnifiedTab.GENERAL_CHAT

                    // Option 1: સ્માર્ટ એજન્ટ
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (agentActive) SarthiForestGreen else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { onSelectTab(NavinAiUnifiedTab.SMART_AGENT) }
                            .testTag("navin_mode_smart_agent")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = if (agentActive) Color.White else palette.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "સ્માર્ટ એજન્ટ",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (agentActive) Color.White else palette.textPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    // Option 2: સામાન્ય ચેટ
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (generalActive) SarthiForestGreen else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { onSelectTab(NavinAiUnifiedTab.GENERAL_CHAT) }
                            .testTag("navin_mode_general_chat")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = null,
                                tint = if (generalActive) Color.White else palette.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "સામાન્ય ચેટ",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (generalActive) Color.White else palette.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 0.8.dp, color = com.example.ui.sarthi.SarthiRoyalGold.copy(alpha = 0.35f))
        }
    }
}
