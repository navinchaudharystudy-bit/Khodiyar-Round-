package com.example.ui.ai

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.OfficerSession
import com.example.ui.sarthi.SarthiAiScreen
import com.example.ui.sarthi.SarthiForestGreen
import com.example.ui.sarthi.SarthiPalette
import com.example.ui.sarthi.SarthiRoyalGold
import com.example.ui.sarthi.sarthiPalette
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.NotoSansGujaratiFontFamily

enum class NavinAiUnifiedTab {
    GENERAL_CHAT, // સામાન્ય ચેટ (Default)
    SMART_AGENT   // સ્માર્ટ એજન્ટ (Existing full Navin AI agent suite)
}

/**
 * Single unified entry point for Navin AI combining:
 * 1. "સામાન્ય ચેટ" (Default) — Official government-grade chat merged from Sarthi AI (reusing `sarthi_ai_chats`).
 * 2. "સ્માર્ટ એજન્ટ" — Existing untouched NavinAiChatScreen with all specialized agents & tools.
 * Zero chat history loss: BOTH histories are accessible inside the History Drawer.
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
    var activeTab by remember { mutableStateOf(NavinAiUnifiedTab.GENERAL_CHAT) }
    var legacySessions by remember { mutableStateOf<List<NavinAiChatSessionRecord>>(emptyList()) }

    LaunchedEffect(activeTab, navinAiMessages.size) {
        legacySessions = NavinAiChatHistoryStore.loadSessions(context)
    }

    when (activeTab) {
        NavinAiUnifiedTab.GENERAL_CHAT -> {
            SarthiAiScreen(
                currentUserId = currentUserId,
                isLocalMode = isLocalMode,
                fieldSummaryHint = fieldSummaryHint,
                onBack = onBackToHome,
                onShowMessage = onShowMessage,
                headerTitle = "Navin AI",
                welcomeHeadline = "નમસ્તે! હું Navin AI છું — તમારો સત્તાવાર વન અને AI સહાયક.",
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
                }
            )
        }

        NavinAiUnifiedTab.SMART_AGENT -> {
            val lightPalette = remember { sarthiPalette(false) }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(lightPalette.background)
            ) {
                // Compact top header bar with switch back to "સામાન્ય ચેટ"
                Surface(
                    color = Color.White,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { activeTab = NavinAiUnifiedTab.GENERAL_CHAT },
                                modifier = Modifier.testTag("navin_agent_back_to_general")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "સામાન્ય ચેટ પર પાછા જાઓ",
                                    tint = SarthiForestGreen
                                )
                            }
                            NavinAiLogo(
                                size = 26.dp,
                                primaryColor = SarthiForestGreen,
                                accentColor = SarthiRoyalGold,
                                contentDescription = "Navin AI"
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Navin AI • સ્માર્ટ એજન્ટ",
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = SarthiForestGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "ગુજરાત વન વિભાગ • ખાસ એજન્ટ મોડ",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 10.sp,
                                    color = lightPalette.textMuted,
                                    maxLines = 1
                                )
                            }
                        }
                        NavinAiModeSegmentedSwitch(
                            palette = lightPalette,
                            activeTab = activeTab,
                            onSelectTab = { activeTab = it }
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                        onOpenSettings = onOpenSettings
                    )
                }
            }
        }
    }
}

/**
 * Official 2-option segmented mode switch:
 *  1. સામાન્ય ચેટ (Forest Green #1B4332 active, white text)
 *  2. સ્માર્ટ એજન્ટ (Thin Heritage Gold #B0892B border, dark green text when inactive)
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val generalActive = activeTab == NavinAiUnifiedTab.GENERAL_CHAT
                val agentActive = activeTab == NavinAiUnifiedTab.SMART_AGENT

                // Option 1: સામાન્ય ચેટ
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (generalActive) SarthiForestGreen else Color.Transparent,
                    border = BorderStroke(
                        1.dp,
                        if (generalActive) SarthiForestGreen else SarthiRoyalGold
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(12.dp))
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
                            tint = if (generalActive) Color.White else palette.primaryOnDarkSafe,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "સામાન્ય ચેટ",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (generalActive) Color.White else palette.primaryOnDarkSafe,
                            maxLines = 1
                        )
                    }
                }

                // Option 2: સ્માર્ટ એજન્ટ
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (agentActive) SarthiForestGreen else Color.Transparent,
                    border = BorderStroke(
                        1.dp,
                        if (agentActive) SarthiForestGreen else SarthiRoyalGold
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(12.dp))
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
                            tint = if (agentActive) SarthiRoyalGold else palette.primaryOnDarkSafe,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "સ્માર્ટ એજન્ટ",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (agentActive) Color.White else palette.primaryOnDarkSafe,
                            maxLines = 1
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.8.dp, color = palette.border)
        }
    }
}
