package com.example.ui.sarthi

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderEnglishSansFamily
import java.util.Locale

/**
 * Completely isolated Sarthi AI Direct Chat Screen.
 * - Official light theme (#F7F4E8 Ivory Cream bg, #FFFFFF cards/input, #0B3624 Forest Green, #D4AF37 Royal Gold).
 * - Opens DIRECTLY to AI Chat (welcome + 10 Quick Access Cards in 2-column grid).
 * - Zero dependency on or edits to Navin AI.
 */
@Composable
fun SarthiAiScreen(
    currentUserId: String,
    isLocalMode: Boolean,
    fieldSummaryHint: String = "",
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val vm: SarthiViewModel = viewModel(
        key = "sarthi_ai_${currentUserId}_$isLocalMode",
        factory = SarthiViewModel.Factory(app, currentUserId, isLocalMode)
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showVoiceSheet by remember { mutableStateOf(false) }
    var speakingMessageId by remember { mutableStateOf<String?>(null) }
    var pendingAutoSpeakAfterVoice by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    // Status notices
    LaunchedEffect(state.statusNotice) {
        val msg = state.statusNotice
        if (!msg.isNullOrBlank()) {
            onShowMessage(msg)
            vm.clearStatusNotice()
        }
    }

    // Text-To-Speech lifecycle
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        val tts = TextToSpeech(context.applicationContext) { /* init callback */ }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { speakingMessageId = null }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { speakingMessageId = null }
        })
        ttsEngine = tts
        onDispose {
            runCatching { tts.stop() }
            runCatching { tts.shutdown() }
            ttsEngine = null
        }
    }

    fun speakMessage(messageId: String, rawText: String) {
        val tts = ttsEngine ?: return
        if (speakingMessageId == messageId) {
            runCatching { tts.stop() }
            speakingMessageId = null
            return
        }
        val langTag = state.settings.language.ttsLocaleTag
        val locale = Locale.forLanguageTag(langTag)
        val res = runCatching { tts.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_MISSING_DATA)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            runCatching { tts.setLanguage(Locale("en", "IN")) }
        }
        val cleanText = stripFormattingForSpeech(rawText)
        speakingMessageId = messageId
        tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, messageId)
    }

    // Auto-speak completed AI reply if user toggled Auto-Speak or used Voice Assistant
    val lastMessage = state.messages.lastOrNull()
    LaunchedEffect(lastMessage?.id, lastMessage?.isStreaming) {
        if (lastMessage != null && !lastMessage.isUser && !lastMessage.isStreaming && !lastMessage.isError && lastMessage.text.isNotBlank()) {
            if (state.settings.autoSpeakReplies || pendingAutoSpeakAfterVoice) {
                pendingAutoSpeakAfterVoice = false
                speakMessage(lastMessage.id, lastMessage.text)
            }
        }
    }

    // Auto-scroll smoothly as tokens stream in
    LaunchedEffect(state.messages.size, lastMessage?.text?.length) {
        if (state.messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(state.messages.lastIndex) }
        }
    }

    // Photo Picker (Zero permission required — Play Policy compliant)
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) vm.attachUri(uri)
    }

    // Document Picker (PDF, .docx, .xlsx, .txt, .csv)
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) vm.attachUri(uri)
    }

    // Voice Input Launcher (RecognizerIntent)
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                inputText = spoken
                if (pendingAutoSpeakAfterVoice) {
                    vm.sendMessage(spoken, fieldSummaryHint)
                    inputText = ""
                }
            }
        }
    }

    fun launchSpeechRecognizer(autoSendAndSpeak: Boolean) {
        pendingAutoSpeakAfterVoice = autoSendAndSpeak
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, state.settings.language.speechLocale)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Sarthi AI ને બોલીને પૂછો...")
        }
        runCatching {
            speechLauncher.launch(intent)
        }.onFailure {
            pendingAutoSpeakAfterVoice = false
            onShowMessage("આ ફોનમાં વોઈસ ઈનપુટ ઉપલબ્ધ નથી.")
        }
    }

    // Modal Bottom Sheets
    if (showHistorySheet) {
        SarthiHistorySheet(
            sessions = state.sessions,
            activeSessionId = state.activeSessionId,
            onNewChat = { vm.startNewChat() },
            onSelectSession = { vm.resumeSession(it) },
            onDeleteSession = { vm.deleteSession(it) },
            onDismiss = { showHistorySheet = false }
        )
    }
    if (showSettingsSheet) {
        SarthiSettingsSheet(
            settings = state.settings,
            providerStates = state.providerStates,
            onSaveSettings = { vm.updateSettings(it) },
            onRefreshStatuses = { vm.refreshProviderStatuses() },
            onDismiss = { showSettingsSheet = false }
        )
    }
    if (showAttachmentSheet) {
        SarthiAttachmentSheet(
            onPickImage = {
                imagePickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickDocument = {
                documentPickerLauncher.launch(
                    arrayOf(
                        "application/pdf",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "text/plain",
                        "text/csv"
                    )
                )
            },
            onDismiss = { showAttachmentSheet = false }
        )
    }
    if (showVoiceSheet) {
        SarthiVoiceAssistantSheet(
            language = state.settings.language,
            isSpeaking = speakingMessageId != null,
            onStartListening = { launchSpeechRecognizer(autoSendAndSpeak = true) },
            onStopSpeaking = {
                runCatching { ttsEngine?.stop() }
                speakingMessageId = null
            },
            onDismiss = { showVoiceSheet = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SarthiIvoryBg)
            .imePadding()
    ) {
        // ─── 1. Light Official Top Header Bar ────────────────────────────────
        Surface(
            color = Color.White,
            shadowElevation = 2.dp,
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
                        modifier = Modifier.testTag("sarthi_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "પાછા જાઓ",
                            tint = SarthiForestGreen
                        )
                    }

                    SarthiAiLogo(
                        size = 30.dp,
                        strokeColor = SarthiForestGreen,
                        accentColor = SarthiRoyalGold,
                        contentDescriptionText = "Sarthi AI"
                    )
                    Spacer(Modifier.width(8.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sarthi AI",
                            fontFamily = HeaderEnglishSansFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = SarthiForestGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (state.settings.selectedProvider == SarthiProvider.AUTO) {
                                "Auto Mode (Gemini) • ${state.settings.language.labelNative}"
                            } else {
                                "Google Gemini • Connected (સક્રિય)"
                            },
                            fontFamily = GujaratiFontFamily,
                            fontSize = 10.5.sp,
                            color = Color(0xFF166534),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Right action buttons: Voice Assistant, Chat History, Settings
                    IconButton(
                        onClick = { showVoiceSheet = true },
                        modifier = Modifier.testTag("sarthi_header_voice_btn")
                    ) {
                        Icon(
                            imageVector = if (speakingMessageId != null) Icons.Filled.GraphicEq else Icons.Outlined.HeadsetMic,
                            contentDescription = "વોઈસ સહાયક",
                            tint = if (speakingMessageId != null) SarthiRoyalGold else SarthiForestGreen
                        )
                    }
                    IconButton(
                        onClick = { showHistorySheet = true },
                        modifier = Modifier.testTag("sarthi_header_history_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = "ચેટ હિસ્ટ્રી",
                            tint = SarthiForestGreen
                        )
                    }
                    IconButton(
                        onClick = { showSettingsSheet = true },
                        modifier = Modifier.testTag("sarthi_header_settings_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Sarthi AI સેટિંગ્સ",
                            tint = SarthiForestGreen
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = SarthiRoyalGold.copy(alpha = 0.35f))
            }
        }

        // ─── 2. Direct Chat Content (Empty State Welcome + 10 Cards OR Messages) ─
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.messages.isEmpty()) {
                SarthiWelcomeAndQuickCards(
                    onCardClick = { card -> vm.openQuickCard(card, fieldSummaryHint) },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.messages, key = { it.id }) { msg ->
                        if (msg.isUser) {
                            SarthiUserBubble(message = msg)
                        } else {
                            SarthiAiBubble(
                                message = msg,
                                isSpeaking = speakingMessageId == msg.id,
                                isRegenerateEnabled = !state.isGenerating,
                                onCopy = {
                                    copyToClipboard(context, msg.text)
                                    onShowMessage("જવાબ કોપી થઈ ગયો છે.")
                                },
                                onShare = {
                                    shareText(context, msg.text)
                                },
                                onRegenerate = {
                                    vm.regenerateLastReply(fieldSummaryHint)
                                },
                                onToggleSpeak = {
                                    speakMessage(msg.id, msg.text)
                                },
                                onOpenSourceUrl = { url ->
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // ─── 3. Fixed Bottom White Rounded Input Bar ─────────────────────────
        Surface(
            color = Color.Transparent,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Pending Attachment Pill
                if (state.isLoadingAttachment) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, SarthiRoyalGold.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = SarthiForestGreen)
                            Text("ફાઈલ તૈયાર થઈ રહી છે...", fontFamily = GujaratiFontFamily, fontSize = 12.sp, color = SarthiTextDark)
                        }
                    }
                } else state.pendingAttachment?.let { att ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, SarthiRoyalGold.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (att.kind == SarthiAttachmentKind.IMAGE) Icons.Outlined.Image else Icons.Outlined.Description,
                                contentDescription = null,
                                tint = SarthiForestGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${att.kind.labelGu}: ${att.displayName}",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                color = SarthiTextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(onClick = { vm.clearPendingAttachment() }) {
                                Icon(Icons.Filled.Close, contentDescription = "ફાઈલ હટાવો", modifier = Modifier.size(16.dp), tint = SarthiTextMuted)
                            }
                        }
                    }
                }

                // Active Web Search status badge
                if (state.webSearchEnabled) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = SarthiForestGreen.copy(alpha = 0.1f),
                        border = BorderStroke(0.8.dp, SarthiForestGreen.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.Language, contentDescription = null, tint = SarthiForestGreen, modifier = Modifier.size(13.dp))
                            Text(
                                text = "વેબ સર્ચ ચાલુ છે",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SarthiForestGreen
                            )
                        }
                    }
                }

                // Main Rounded White Input Bar
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, SarthiRoyalGold.copy(alpha = 0.45f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // + Attachment Button (48.dp target)
                        IconButton(
                            onClick = { showAttachmentSheet = true },
                            modifier = Modifier.testTag("sarthi_attach_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "ફાઈલ અથવા ફોટો જોડો",
                                tint = SarthiForestGreen
                            )
                        }

                        // Text Input Field
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp, max = 110.dp)
                                .padding(horizontal = 2.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (inputText.isEmpty()) {
                                Text(
                                    text = "ગુજરાતી, હિન્દી કે અંગ્રેજીમાં પૂછો...",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 13.5.sp,
                                    color = SarthiTextMuted.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                textStyle = TextStyle(
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    color = SarthiTextDark
                                ),
                                cursorBrush = SolidColor(SarthiForestGreen),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if (!state.isGenerating && (inputText.isNotBlank() || state.pendingAttachment != null)) {
                                            vm.sendMessage(inputText, fieldSummaryHint)
                                            inputText = ""
                                        }
                                    }
                                ),
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sarthi_chat_input")
                            )
                        }

                        // Voice Input (Mic)
                        IconButton(
                            onClick = { launchSpeechRecognizer(autoSendAndSpeak = false) },
                            modifier = Modifier.testTag("sarthi_mic_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Mic,
                                contentDescription = "અવાજથી લખો",
                                tint = SarthiForestGreen
                            )
                        }

                        // Web Search Toggle (Globe)
                        IconButton(
                            onClick = { vm.toggleWebSearch() },
                            modifier = Modifier.testTag("sarthi_web_search_toggle")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (state.webSearchEnabled) SarthiForestGreen else Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Language,
                                    contentDescription = if (state.webSearchEnabled) "વેબ સર્ચ બંધ કરો" else "વેબ સર્ચ ચાલુ કરો",
                                    tint = if (state.webSearchEnabled) SarthiRoyalGold else SarthiTextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Forest Green Circular Send / Stop Button (48.dp touch target)
                        IconButton(
                            onClick = {
                                if (state.isGenerating) {
                                    vm.cancelGeneration()
                                } else if (inputText.isNotBlank() || state.pendingAttachment != null) {
                                    vm.sendMessage(inputText, fieldSummaryHint)
                                    inputText = ""
                                }
                            },
                            modifier = Modifier.testTag("sarthi_send_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.isGenerating) Color(0xFFB91C1C)
                                        else if (inputText.isNotBlank() || state.pendingAttachment != null) SarthiForestGreen
                                        else SarthiForestGreen.copy(alpha = 0.45f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (state.isGenerating) Icons.Filled.Stop else Icons.AutoMirrored.Filled.Send,
                                    contentDescription = if (state.isGenerating) "રોકો" else "મોકલો",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SarthiWelcomeAndQuickCards(
    onCardClick: (SarthiQuickCard) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    border = BorderStroke(1.5.dp, SarthiRoyalGold.copy(alpha = 0.65f)),
                    shadowElevation = 3.dp,
                    modifier = Modifier.size(62.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        SarthiAiLogo(
                            size = 38.dp,
                            strokeColor = SarthiForestGreen,
                            accentColor = SarthiRoyalGold,
                            contentDescriptionText = "Sarthi AI"
                        )
                    }
                }
                Text(
                    text = "નમસ્તે! હું Sarthi AI છું — તમારો સત્તાવાર વન અને AI સહાયક.",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    lineHeight = 25.sp,
                    color = SarthiForestGreen,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                Text(
                    text = "નીચેના વિષય પસંદ કરો અથવા સીધો પ્રશ્ન લખો / બોલો.",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.5.sp,
                    color = SarthiTextMuted,
                    textAlign = TextAlign.Center
                )
            }
        }

        // 10 Quick Access Cards in a clean 2-column grid
        items(SARTHI_QUICK_CARDS.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { card ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, SarthiRoyalGold.copy(alpha = 0.30f)),
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 78.dp)
                            .clickable { onCardClick(card) }
                            .testTag("sarthi_quick_card_${card.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(SarthiForestGreen.copy(alpha = 0.08f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = card.icon,
                                        contentDescription = card.title,
                                        tint = SarthiForestGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = card.title,
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    lineHeight = 16.sp,
                                    color = SarthiTextDark,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                text = card.subtitle,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 10.5.sp,
                                color = SarthiTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SarthiUserBubble(message: SarthiMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            color = SarthiForestGreen,
            shadowElevation = 1.dp,
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (message.attachmentSummary.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Text(
                            text = message.attachmentSummary,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            color = SarthiRoyalGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = message.text,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun SarthiAiBubble(
    message: SarthiMessage,
    isSpeaking: Boolean,
    isRegenerateEnabled: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onRegenerate: () -> Unit,
    onToggleSpeak: () -> Unit,
    onOpenSourceUrl: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            color = if (message.isError) Color(0xFFFFF7ED) else Color.White,
            border = BorderStroke(
                1.dp,
                if (message.isError) Color(0xFFF59E0B).copy(alpha = 0.55f) else SarthiRoyalGold.copy(alpha = 0.32f)
            ),
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(0.95f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SarthiAiLogo(size = 18.dp, contentDescriptionText = null)
                    Text(
                        text = message.modelLabel.ifBlank { "Sarthi AI" },
                        fontFamily = HeaderEnglishSansFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = SarthiForestGreen
                    )
                    if (message.webSearchUsed) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFFDCFCE7)
                        ) {
                            Text(
                                text = "વેબ સ્ત્રોત",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF166534),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                if (message.isStreaming && message.text.isBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = SarthiForestGreen
                        )
                        Text(
                            text = "Sarthi AI જવાબ તૈયાર કરી રહ્યું છે...",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 13.sp,
                            color = SarthiTextMuted
                        )
                    }
                } else {
                    Text(
                        text = if (message.isStreaming) "${message.text} ▍" else message.text,
                        fontFamily = GujaratiFontFamily,
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                        color = if (message.isError) Color(0xFF92400E) else SarthiTextDark
                    )
                }

                // Grounding Web Sources
                if (message.sources.isNotEmpty()) {
                    HorizontalDivider(color = SarthiBorderNeutral)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "સંદર્ભ સ્ત્રોતો:",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = SarthiForestGreen
                        )
                        message.sources.take(4).forEach { src ->
                            Text(
                                text = "↗ ${src.title}",
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 11.5.sp,
                                color = Color(0xFF1D4ED8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clickable { onOpenSourceUrl(src.url) }
                                    .padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        // Action Bar under every completed AI message: કોપી, શેર, ફરી બનાવો, સાંભળો
        if (!message.isStreaming && message.text.isNotBlank()) {
            Row(
                modifier = Modifier.padding(start = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SarthiActionChip("કોપી", Icons.Outlined.ContentCopy, onCopy, "sarthi_action_copy")
                SarthiActionChip("શેર", Icons.Outlined.Share, onShare, "sarthi_action_share")
                SarthiActionChip(
                    label = "ફરી બનાવો",
                    icon = Icons.Outlined.Refresh,
                    onClick = { if (isRegenerateEnabled) onRegenerate() },
                    tag = "sarthi_action_regenerate"
                )
                SarthiActionChip(
                    label = if (isSpeaking) "રોકો" else "સાંભળો",
                    icon = if (isSpeaking) Icons.Filled.Stop else Icons.Outlined.VolumeUp,
                    onClick = onToggleSpeak,
                    tag = "sarthi_action_speak",
                    highlighted = isSpeaking
                )
            }
        }
    }
}

@Composable
private fun SarthiActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    tag: String,
    highlighted: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (highlighted) SarthiForestGreen else Color.White,
        border = BorderStroke(
            0.8.dp,
            if (highlighted) SarthiForestGreen else SarthiRoyalGold.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) SarthiRoyalGold else SarthiForestGreen,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (highlighted) Color.White else SarthiTextDark,
                maxLines = 1
            )
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Sarthi AI", text))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Sarthi AI જવાબ શેર કરો"))
    }
}

private fun stripFormattingForSpeech(raw: String): String = raw
    .replace(Regex("[*#`~_]+"), "")
    .replace(Regex("\\s+"), " ")
    .trim()
