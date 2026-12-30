package com.example.ui.sarthi

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderEnglishSansFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SarthiHistorySheet(
    sessions: List<SarthiChatSession>,
    activeSessionId: String,
    onNewChat: () -> Unit,
    onSelectSession: (SarthiChatSession) -> Unit,
    onDeleteSession: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.History, contentDescription = null, tint = SarthiForestGreen)
                    Text(
                        text = "Sarthi AI ચેટ હિસ્ટ્રી",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = SarthiForestGreen
                    )
                }
                FilledTonalButton(
                    onClick = {
                        onNewChat()
                        onDismiss()
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = SarthiForestGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("sarthi_history_new_chat_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("નવી ચેટ", fontFamily = GujaratiFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = SarthiRoyalGold.copy(alpha = 0.25f))
            Spacer(Modifier.height(10.dp))

            if (sessions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Outlined.Forum,
                            contentDescription = null,
                            tint = SarthiTextMuted.copy(alpha = 0.5f),
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "હજુ કોઈ જૂની વાતચીત સેવ નથી.",
                            fontFamily = GujaratiFontFamily,
                            color = SarthiTextMuted,
                            fontSize = 14.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sessions, key = { it.id }) { item ->
                        val isActive = item.id == activeSessionId
                        val dateText = remember(item.updatedAtMillis) {
                            SimpleDateFormat("dd/MM/yy • hh:mm a", Locale.US).format(Date(item.updatedAtMillis))
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isActive) SarthiIvoryBg else Color.White,
                            border = BorderStroke(
                                1.dp,
                                if (isActive) SarthiRoyalGold else SarthiBorderNeutral
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectSession(item)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        fontFamily = GujaratiFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = SarthiTextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "$dateText  •  ${item.messages.size} સંદેશ",
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontSize = 11.5.sp,
                                        color = SarthiTextMuted
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteSession(item.id) },
                                    modifier = Modifier.testTag("sarthi_delete_session_${item.id}")
                                ) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "વાતચીત કાઢી નાખો",
                                        tint = Color(0xFFB91C1C)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SarthiSettingsSheet(
    settings: SarthiSettings,
    providerStates: List<SarthiProviderState>,
    onSaveSettings: (SarthiSettings) -> Unit,
    onRefreshStatuses: () -> Unit,
    onDismiss: () -> Unit
) {
    LaunchedEffect(Unit) {
        onRefreshStatuses()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, tint = SarthiForestGreen)
                    Text(
                        text = "Sarthi AI સેટિંગ્સ",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = SarthiForestGreen
                    )
                }
                IconButton(onClick = onRefreshStatuses) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "સ્થિતિ તાજી કરો", tint = SarthiForestGreen)
                }
            }

            HorizontalDivider(color = SarthiRoyalGold.copy(alpha = 0.25f))

            Text(
                text = "Google Gemini • Connected (સક્રિય)",
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = SarthiForestGreen
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                providerStates.forEach { st ->
                    val selected = settings.selectedProvider == st.provider
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) SarthiIvoryBg else Color.White,
                        border = BorderStroke(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) SarthiForestGreen else SarthiBorderNeutral
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSaveSettings(settings.copy(selectedProvider = st.provider))
                            }
                            .testTag("sarthi_model_option_${st.provider.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onSaveSettings(settings.copy(selectedProvider = st.provider)) },
                                colors = RadioButtonDefaults.colors(selectedColor = SarthiForestGreen)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = st.provider.displayName,
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = SarthiTextDark
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color(0xFFDCFCE7),
                                        border = BorderStroke(
                                            0.7.dp,
                                            Color(0xFF16A34A).copy(alpha = 0.45f)
                                        )
                                    ) {
                                        Text(
                                            text = st.status.badgeGu,
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF166534),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = st.detailGu,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 11.5.sp,
                                    color = SarthiTextMuted
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "જવાબ અને અવાજની ભાષા",
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = SarthiTextDark
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SarthiLanguage.entries.forEach { lang ->
                    val selected = settings.language == lang
                    FilterChip(
                        selected = selected,
                        onClick = { onSaveSettings(settings.copy(language = lang)) },
                        label = {
                            Text(
                                text = lang.labelNative,
                                fontFamily = if (lang == SarthiLanguage.ENGLISH) HeaderEnglishSansFamily else GujaratiFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SarthiForestGreen,
                            selectedLabelColor = Color.White,
                            containerColor = SarthiSurfaceSoft,
                            labelColor = SarthiTextDark
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = SarthiRoyalGold.copy(alpha = 0.4f),
                            selectedBorderColor = SarthiForestGreen
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("sarthi_lang_${lang.code}")
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SarthiSurfaceSoft,
                border = BorderStroke(1.dp, SarthiBorderNeutral),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ડિફૉલ્ટ વેબ સર્ચ",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                                color = SarthiTextDark
                            )
                            Text(
                                text = "નવી ચેટમાં લાઈવ ગ્રાઉન્ડિંગ ચાલુ રાખો",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = SarthiTextMuted
                            )
                        }
                        Switch(
                            checked = settings.webSearchDefault,
                            onCheckedChange = { onSaveSettings(settings.copy(webSearchDefault = it)) },
                            colors = SwitchDefaults.colors(checkedTrackColor = SarthiForestGreen)
                        )
                    }
                    HorizontalDivider(color = SarthiBorderNeutral)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "જવાબ આપમેળે સંભળાવો (TTS)",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                                color = SarthiTextDark
                            )
                            Text(
                                text = "AI જવાબ પૂર્ણ થતાં અવાજમાં વાંચશે",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = SarthiTextMuted
                            )
                        }
                        Switch(
                            checked = settings.autoSpeakReplies,
                            onCheckedChange = { onSaveSettings(settings.copy(autoSpeakReplies = it)) },
                            colors = SwitchDefaults.colors(checkedTrackColor = SarthiForestGreen)
                        )
                    }
                }
            }

            Text(
                text = "સુરક્ષા નોંધ: કોઈ પણ API Key એપ કોડમાં હાર્ડકોડ કરેલ નથી.",
                fontFamily = GujaratiFontFamily,
                fontSize = 11.sp,
                color = SarthiTextMuted
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SarthiAttachmentSheet(
    onPickImage: () -> Unit,
    onPickDocument: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "ફાઈલ અથવા ફોટો જોડો",
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = SarthiForestGreen
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SarthiSurfaceSoft,
                border = BorderStroke(1.dp, SarthiRoyalGold.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onDismiss()
                        onPickImage()
                    }
                    .testTag("sarthi_attach_image_btn")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(SarthiForestGreen.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Image, contentDescription = null, tint = SarthiForestGreen)
                    }
                    Column {
                        Text("ફોટો / ઈમેજ", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = SarthiTextDark)
                        Text("JPG, PNG, WEBP — ઝડપી વિઝ્યુઅલ વિશ્લેષણ", fontFamily = GujaratiFontFamily, fontSize = 12.sp, color = SarthiTextMuted)
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SarthiSurfaceSoft,
                border = BorderStroke(1.dp, SarthiRoyalGold.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onDismiss()
                        onPickDocument()
                    }
                    .testTag("sarthi_attach_doc_btn")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(SarthiRoyalGold.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Description, contentDescription = null, tint = SarthiForestGreen)
                    }
                    Column {
                        Text("PDF, Word (.docx), Excel (.xlsx)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = SarthiTextDark)
                        Text("દસ્તાવેજ, પત્રો કે રિપોર્ટ શીટનો સારાંશ", fontFamily = GujaratiFontFamily, fontSize = 12.sp, color = SarthiTextMuted)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SarthiVoiceAssistantSheet(
    language: SarthiLanguage,
    isSpeaking: Boolean,
    onStartListening: () -> Unit,
    onStopSpeaking: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SarthiAiLogo(size = 54.dp, contentDescriptionText = "Sarthi Voice Assistant")
            Text(
                text = "Sarthi વોઈસ સહાયક",
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = SarthiForestGreen
            )
            Text(
                text = "${language.labelNative} માં બોલીને પ્રશ્ન પૂછો — જવાબ સીધો ચેટમાં અને અવાજમાં મળશે.",
                fontFamily = GujaratiFontFamily,
                fontSize = 13.sp,
                color = SarthiTextMuted
            )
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
                        containerColor = SarthiForestGreen,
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
                    Text("બોલવાનું શરૂ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
                if (isSpeaking) {
                    OutlinedButton(
                        onClick = onStopSpeaking,
                        border = BorderStroke(1.dp, Color(0xFFB91C1C)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.heightIn(min = 50.dp)
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, tint = Color(0xFFB91C1C))
                        Spacer(Modifier.width(4.dp))
                        Text("બંધ", fontFamily = GujaratiFontFamily, color = Color(0xFFB91C1C))
                    }
                }
            }
        }
    }
}
