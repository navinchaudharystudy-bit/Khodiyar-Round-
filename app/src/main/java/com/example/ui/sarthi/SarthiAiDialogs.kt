package com.example.ui.sarthi

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.ai.NavinAiChatSessionRecord
import com.example.ui.ai.NavinAiLogo
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.NotoSansGujaratiFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Merged Slide-over History Drawer for Navin AI.
 * Preserves and displays BOTH:
 *  - All saved general chat sessions from `sarthi_ai_chats` (cloud + local, zero data loss)
 *  - All saved Smart Agent sessions from `NavinAiChatHistoryStore`
 */
@Composable
fun SarthiHistorySideDrawer(
    visible: Boolean,
    palette: SarthiPalette,
    sessions: List<SarthiChatSession>,
    activeSessionId: String,
    legacyNavinSessions: List<NavinAiChatSessionRecord> = emptyList(),
    language: SarthiLanguage = SarthiLanguage.GUJARATI,
    autoSpeakEnabled: Boolean = false,
    isSpeaking: Boolean = false,
    onSelectLanguage: (SarthiLanguage) -> Unit = {},
    onToggleAutoSpeak: (Boolean) -> Unit = {},
    onOpenVoiceSheet: () -> Unit = {},
    onStopSpeaking: () -> Unit = {},
    onNewChat: () -> Unit,
    onSelectSession: (SarthiChatSession) -> Unit,
    onDeleteSession: (String) -> Unit,
    onSelectLegacyNavinSession: (NavinAiChatSessionRecord) -> Unit = {},
    onDeleteLegacyNavinSession: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val totalCount = sessions.size + legacyNavinSessions.size
    val accentGreen = if (palette.isDark) Color(0xFF74C69D) else Color(0xFF00441B)

    Box(modifier = Modifier.fillMaxSize()) {
        // Dimmed backdrop scrim
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        // Slide-over Left Hamburger Menu Drawer (≡)
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(initialOffsetX = { -it }),
            exit = slideOutHorizontally(targetOffsetX = { -it }),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Surface(
                color = palette.headerSurface,
                shadowElevation = 14.dp,
                shape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp),
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(min = 286.dp, max = 336.dp)
                    .fillMaxWidth(0.86f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    // Drawer header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NavinAiLogo(
                                size = 24.dp,
                                primaryColor = accentGreen,
                                accentColor = palette.accentGold,
                                contentDescription = "Navin AI"
                            )
                            Text(
                                text = "Navin AI મેનુ",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = palette.textPrimary
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("sarthi_history_close_btn")
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "બંધ કરો",
                                tint = palette.textMuted
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Prominent "નવી ચેટ" button
                    Button(
                        onClick = {
                            onNewChat()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF00441B),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("sarthi_history_new_chat_btn")
                    ) {
                        Icon(Icons.Filled.AddComment, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "નવી ચેટ",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = palette.border)
                    Spacer(Modifier.height(10.dp))

                    // 1. ભાષા પસંદગી (Language): ગુજરાતી / हिन्दी / English
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Translate,
                            contentDescription = null,
                            tint = accentGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "ભાષા પસંદગી",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = palette.textPrimary
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SarthiLanguage.entries.forEach { lang ->
                            val selected = lang == language
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) Color(0xFF00441B) else palette.surfaceElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) Color(0xFF00441B) else palette.border
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onSelectLanguage(lang) }
                                    .testTag("drawer_lang_${lang.name.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = when (lang) {
                                            SarthiLanguage.GUJARATI -> "ગુજરાતી"
                                            SarthiLanguage.HINDI -> "हिन्दी"
                                            SarthiLanguage.ENGLISH -> "English"
                                        },
                                        fontFamily = if (lang == SarthiLanguage.ENGLISH) HeaderEnglishSansFamily else NotoSansGujaratiFontFamily,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                        color = if (selected) Color.White else palette.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // 2. સ્પીચ / વોઈસ સેટિંગ્સ (Speech / Audio)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.surfaceElevated,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isSpeaking || autoSpeakEnabled) Icons.Filled.GraphicEq else Icons.Outlined.HeadsetMic,
                                        contentDescription = null,
                                        tint = accentGreen,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "સ્પીચ / વોઈસ સેટિંગ્સ",
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = palette.textPrimary
                                        )
                                        Text(
                                            text = if (autoSpeakEnabled) "ઓટો વાંચન ચાલુ" else "ઓટો વાંચન બંધ",
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontSize = 11.sp,
                                            color = palette.textMuted
                                        )
                                    }
                                }
                                Switch(
                                    checked = autoSpeakEnabled,
                                    onCheckedChange = onToggleAutoSpeak,
                                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF00441B)),
                                    modifier = Modifier.testTag("drawer_auto_speak_switch")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        onOpenVoiceSheet()
                                    },
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, accentGreen.copy(alpha = 0.55f)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("drawer_open_voice_btn")
                                ) {
                                    Icon(Icons.Outlined.Mic, contentDescription = null, tint = accentGreen, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "લાઈવ વોઈસ મોડ",
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accentGreen
                                    )
                                }
                                if (isSpeaking) {
                                    OutlinedButton(
                                        onClick = onStopSpeaking,
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, Color(0xFFDC2626)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Filled.Stop, contentDescription = "રોકો", tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = palette.border)
                    Spacer(Modifier.height(10.dp))

                    // 3. ચેટ હિસ્ટ્રી (Chat History)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = null,
                            tint = accentGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "ચેટ હિસ્ટ્રી ($totalCount)",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = palette.textPrimary
                        )
                    }

                    if (totalCount == 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Forum,
                                    contentDescription = null,
                                    tint = palette.textMuted.copy(alpha = 0.45f),
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "હજુ કોઈ જૂની વાતચીત સેવ નથી.",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    color = palette.textMuted,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (sessions.isNotEmpty()) {
                                item(key = "section_general") {
                                    Text(
                                        text = "સામાન્ય ચેટ (${sessions.size})",
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = palette.primaryOnDarkSafe,
                                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                    )
                                }
                                items(sessions, key = { "sarthi_${it.id}" }) { item ->
                                    val isActive = item.id == activeSessionId
                                    val dateText = remember(item.updatedAtMillis) {
                                        SimpleDateFormat("dd/MM/yy • hh:mm a", Locale.US)
                                            .format(Date(item.updatedAtMillis))
                                    }
                                    DrawerHistoryRow(
                                        palette = palette,
                                        title = item.title,
                                        subtitle = "$dateText • ${item.messages.size} સંદેશ",
                                        badgeLabel = "સામાન્ય",
                                        isActive = isActive,
                                        deleteTag = "sarthi_delete_session_${item.id}",
                                        onClick = {
                                            onSelectSession(item)
                                            onDismiss()
                                        },
                                        onDelete = { onDeleteSession(item.id) }
                                    )
                                }
                            }

                            if (legacyNavinSessions.isNotEmpty()) {
                                item(key = "section_agent") {
                                    Text(
                                        text = "સ્માર્ટ એજન્ટ (${legacyNavinSessions.size})",
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = palette.accentGold,
                                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                                    )
                                }
                                items(legacyNavinSessions, key = { "navin_${it.id}" }) { item ->
                                    val dateText = item.updatedAtLabel.ifBlank {
                                        SimpleDateFormat("dd/MM/yy • hh:mm a", Locale.US)
                                            .format(Date(item.updatedAtMillis))
                                    }
                                    DrawerHistoryRow(
                                        palette = palette,
                                        title = item.title,
                                        subtitle = "$dateText • ${item.messages.size} સંદેશ",
                                        badgeLabel = "એજન્ટ",
                                        isActive = false,
                                        deleteTag = "navin_delete_session_${item.id}",
                                        onClick = {
                                            onSelectLegacyNavinSession(item)
                                            onDismiss()
                                        },
                                        onDelete = { onDeleteLegacyNavinSession(item.id) }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "ગુજરાત વન વિભાગ • Khodiyar Round",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.sp,
                        color = palette.textMuted,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerHistoryRow(
    palette: SarthiPalette,
    title: String,
    subtitle: String,
    badgeLabel: String,
    isActive: Boolean,
    deleteTag: String,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) palette.surfaceElevated else palette.cardSurface,
        border = BorderStroke(
            1.dp,
            if (isActive) palette.accentGold else palette.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (isActive || badgeLabel == "એજન્ટ") palette.accentGold else palette.primaryOnDarkSafe.copy(alpha = 0.45f))
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (badgeLabel == "એજન્ટ") palette.accentGold.copy(alpha = 0.16f) else palette.primaryOnDarkSafe.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = badgeLabel,
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (badgeLabel == "એજન્ટ") palette.accentGold else palette.primaryOnDarkSafe,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontFamily = HeaderEnglishSansFamily,
                    fontSize = 11.sp,
                    color = palette.textMuted
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag(deleteTag)
            ) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "વાતચીત કાઢી નાખો",
                    tint = Color(0xFFDC2626),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SarthiVoiceAssistantSheet(
    palette: SarthiPalette,
    language: SarthiLanguage,
    isSpeaking: Boolean,
    autoSpeakEnabled: Boolean,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onStartListening: () -> Unit,
    onStopSpeaking: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.cardSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NavinAiLogo(
                size = 52.dp,
                primaryColor = com.example.ui.ai.NavinAiStarForestGreen,
                accentColor = com.example.ui.ai.NavinAiStarRoyalGold,
                contentDescription = "Navin AI વોઈસ સહાયક"
            )
            Text(
                text = "લાઈવ વોઈસ / ઓડિયો સહાયક",
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = palette.textPrimary
            )
            Text(
                text = "${language.labelNative} માં બોલીને પ્રશ્ન પૂછો — જવાબ સીધો ચેટમાં અને અવાજમાં મળશે.",
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 13.sp,
                color = palette.textMuted
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.surfaceElevated,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "જવાબ આપમેળે વાંચો (Auto TTS)",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary
                    )
                    Switch(
                        checked = autoSpeakEnabled,
                        onCheckedChange = onToggleAutoSpeak,
                        colors = SwitchDefaults.colors(checkedTrackColor = palette.primary)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        onDismiss()
                        onStartListening()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("sarthi_voice_sheet_mic_btn")
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("બોલવાનું શરૂ કરો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
                if (isSpeaking) {
                    OutlinedButton(
                        onClick = onStopSpeaking,
                        border = BorderStroke(1.dp, Color(0xFFDC2626)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.heightIn(min = 50.dp)
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, tint = Color(0xFFDC2626))
                        Spacer(Modifier.width(4.dp))
                        Text("બંધ", fontFamily = NotoSansGujaratiFontFamily, color = Color(0xFFDC2626))
                    }
                }
            }
        }
    }
}
