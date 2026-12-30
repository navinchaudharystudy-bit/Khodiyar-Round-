package com.example.ui.sarthi

import android.Manifest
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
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
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.NotoSansGujaratiFontFamily
import com.example.util.LocationHelper
import java.util.Locale

/**
 * Redesigned official government-grade Sarthi AI Screen.
 * - Colors: Forest Green (#1B4332), Heritage Gold (#B0892B), Warm Ivory (#F6F5F0), Dark Mode (#0F1F18 / #162C22).
 * - Font: Noto Sans Gujarati.
 * - Single-row horizontal snapping strip of 8 core modules with indicator dots.
 * - 3 Quick Official Prompts ("ઝડપી પ્રશ્નો").
 * - Smooth transition between Welcome & Interactive Chat view with "વિષયો પર પાછા જાઓ" pill.
 * - Floating bottom composer with "+" popup menu (ફોટો, PDF/ડોક્યુમેન્ટ, GPS લોકેશન), Web Search toggle, pulsing Mic, Send button.
 * - Slide-over right-edge History Drawer.
 */
@Composable
fun SarthiAiScreen(
    currentUserId: String,
    isLocalMode: Boolean,
    fieldSummaryHint: String = "",
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    headerTitle: String = "Navin AI",
    welcomeHeadline: String = "નમસ્તે! હું Navin AI છું — તમારો સત્તાવાર વન અને AI સહાયક.",
    legacyNavinSessions: List<com.example.ui.ai.NavinAiChatSessionRecord> = emptyList(),
    onSelectLegacyNavinSession: (com.example.ui.ai.NavinAiChatSessionRecord) -> Unit = {},
    onDeleteLegacyNavinSession: (String) -> Unit = {},
    modeSwitchBar: (@Composable (SarthiPalette) -> Unit)? = null,
    customBody: (@Composable (SarthiPalette) -> Unit)? = null,
    onCustomBodyBack: (() -> Unit)? = null,
    onCustomNewChat: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val vm: SarthiViewModel = viewModel(
        key = "sarthi_ai_${currentUserId}_$isLocalMode",
        factory = SarthiViewModel.Factory(app, currentUserId, isLocalMode)
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val palette = remember(state.settings.darkMode) { sarthiPalette(state.settings.darkMode) }
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var showHistoryDrawer by remember { mutableStateOf(false) }
    var showLanguageMenu by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showVoiceSheet by remember { mutableStateOf(false) }
    var isVoiceRecording by remember { mutableStateOf(false) }
    var speakingMessageId by remember { mutableStateOf<String?>(null) }
    var pendingAutoSpeakAfterVoice by remember { mutableStateOf(false) }

    BackHandler {
        when {
            showHistoryDrawer -> showHistoryDrawer = false
            customBody != null -> (onCustomBodyBack ?: onBack).invoke()
            state.messages.isNotEmpty() -> vm.startNewChat()
            else -> onBack()
        }
    }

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
        val tts = TextToSpeech(context.applicationContext) { /* ready */ }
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
        val locale = Locale.forLanguageTag(state.settings.language.ttsLocaleTag)
        val res = runCatching { tts.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_MISSING_DATA)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            runCatching { tts.setLanguage(Locale("en", "IN")) }
        }
        speakingMessageId = messageId
        tts.speak(stripFormattingForSpeech(rawText), TextToSpeech.QUEUE_FLUSH, null, messageId)
    }

    // Auto-speak completed reply if Auto-Speak or Voice Assistant was used
    val lastMessage = state.messages.lastOrNull()
    LaunchedEffect(lastMessage?.id, lastMessage?.isStreaming) {
        if (lastMessage != null && !lastMessage.isUser && !lastMessage.isStreaming && !lastMessage.isError && lastMessage.text.isNotBlank()) {
            if (state.settings.autoSpeakReplies || pendingAutoSpeakAfterVoice) {
                pendingAutoSpeakAfterVoice = false
                speakMessage(lastMessage.id, lastMessage.text)
            }
        }
    }

    // Auto-scroll smoothly during streaming
    LaunchedEffect(state.messages.size, lastMessage?.text?.length) {
        if (state.messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(state.messages.lastIndex) }
        }
    }

    // Photo Picker (zero-permission Android Photo Picker)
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

    // Location Permission Launcher for GPS attachment
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            vm.attachCurrentGpsLocation()
        } else {
            onShowMessage("GPS લોકેશન જોડવા માટે લોકેશન પરવાનગી આપો.")
        }
    }

    // Voice Input Launcher
    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isVoiceRecording = false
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
        isVoiceRecording = true
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, state.settings.language.speechLocale)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "$headerTitle ને બોલીને પૂછો...")
        }
        runCatching {
            speechLauncher.launch(intent)
        }.onFailure {
            isVoiceRecording = false
            pendingAutoSpeakAfterVoice = false
            onShowMessage("આ ફોનમાં વોઈસ ઈનપુટ ઉપલબ્ધ નથી.")
        }
    }

    if (showVoiceSheet) {
        SarthiVoiceAssistantSheet(
            palette = palette,
            language = state.settings.language,
            isSpeaking = speakingMessageId != null,
            autoSpeakEnabled = state.settings.autoSpeakReplies,
            onToggleAutoSpeak = { enabled ->
                vm.updateSettings(state.settings.copy(autoSpeakReplies = enabled))
            },
            onStartListening = { launchSpeechRecognizer(autoSendAndSpeak = true) },
            onStopSpeaking = {
                runCatching { ttsEngine?.stop() }
                speakingMessageId = null
            },
            onDismiss = { showVoiceSheet = false }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            // ─── 1. Compact Official Header (Top Bar) ────────────────────────
            SarthiOfficialHeader(
                palette = palette,
                title = headerTitle,
                language = state.settings.language,
                showLanguageMenu = showLanguageMenu,
                isAudioActive = speakingMessageId != null || state.settings.autoSpeakReplies,
                onBack = onBack,
                onToggleLanguageMenu = { showLanguageMenu = !showLanguageMenu },
                onSelectLanguage = { lang ->
                    vm.setLanguage(lang)
                    showLanguageMenu = false
                },
                onVoiceToggle = { showVoiceSheet = true },
                onOpenHistory = { showHistoryDrawer = true },
                onToggleTheme = { vm.toggleDarkMode() },
                hasBottomSwitch = modeSwitchBar != null
            )

            // Segmented Mode Switch ("સામાન્ય ચેટ" | "સ્માર્ટ એજન્ટ") right below header
            if (modeSwitchBar != null) {
                modeSwitchBar(palette)
            }

            if (customBody != null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    customBody(palette)
                }
            } else {
            // ─── 2. Smooth Transition: Welcome State ↔ Interactive Chat State ─
            AnimatedContent(
                targetState = state.messages.isEmpty(),
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                },
                label = "sarthi_view_transition",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { isWelcome ->
                if (isWelcome) {
                    SarthiWelcomeHome(
                        palette = palette,
                        welcomeHeadline = welcomeHeadline,
                        onModuleClick = { card -> vm.openQuickCard(card, fieldSummaryHint) },
                        onQuickPromptClick = { row -> vm.openQuickPrompt(row, fieldSummaryHint) }
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Top bar pill: "વિષયો પર પાછા જાઓ" + Active Module Badge
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = palette.cardSurface,
                                border = BorderStroke(1.dp, palette.border),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { vm.startNewChat() }
                                    .testTag("sarthi_back_to_topics_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "વિષયો પર પાછા જાઓ",
                                        tint = palette.primaryOnDarkSafe,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "વિષયો પર પાછા જાઓ",
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp,
                                        color = palette.textPrimary
                                    )
                                }
                            }

                            if (state.activeCategoryTitle.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = palette.accentGold.copy(alpha = if (palette.isDark) 0.22f else 0.14f),
                                    border = BorderStroke(0.8.dp, palette.accentGold.copy(alpha = 0.55f)),
                                    modifier = Modifier.widthIn(max = 185.dp)
                                ) {
                                    Text(
                                        text = state.activeCategoryTitle,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        color = if (palette.isDark) palette.accentGold else palette.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(state.messages, key = { it.id }) { msg ->
                                if (msg.isUser) {
                                    SarthiUserBubble(palette = palette, message = msg)
                                } else {
                                    SarthiAiResponseCard(
                                        palette = palette,
                                        message = msg,
                                        isSpeaking = speakingMessageId == msg.id,
                                        isRegenerateEnabled = !state.isGenerating,
                                        onCopy = {
                                            copyToClipboard(context, msg.text)
                                            onShowMessage("જવાબ કોપી થઈ ગયો છે.")
                                        },
                                        onShare = { shareText(context, msg.text) },
                                        onRegenerate = { vm.regenerateLastReply(fieldSummaryHint) },
                                        onToggleSpeak = { speakMessage(msg.id, msg.text) },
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
            }

            // ─── 3. Floating Bottom Composer Bar ─────────────────────────────
            SarthiFloatingComposer(
                palette = palette,
                inputText = inputText,
                isGenerating = state.isGenerating,
                isVoiceRecording = isVoiceRecording,
                webSearchEnabled = state.webSearchEnabled,
                isLoadingAttachment = state.isLoadingAttachment,
                pendingAttachment = state.pendingAttachment,
                showAttachMenu = showAttachMenu,
                onInputChange = { inputText = it },
                onToggleAttachMenu = { showAttachMenu = !showAttachMenu },
                onPickPhoto = {
                    showAttachMenu = false
                    imagePickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onPickDocument = {
                    showAttachMenu = false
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
                onPickGpsLocation = {
                    showAttachMenu = false
                    if (LocationHelper.hasLocationPermission(context)) {
                        vm.attachCurrentGpsLocation()
                    } else {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                },
                onClearAttachment = { vm.clearPendingAttachment() },
                onToggleWebSearch = { vm.toggleWebSearch() },
                onMicClick = { launchSpeechRecognizer(autoSendAndSpeak = false) },
                onSendOrStop = {
                    if (state.isGenerating) {
                        vm.cancelGeneration()
                    } else if (inputText.isNotBlank() || state.pendingAttachment != null) {
                        vm.sendMessage(inputText, fieldSummaryHint)
                        inputText = ""
                    }
                }
            )
            }
        }

        // ─── 4. Merged Slide-Over Side Chat History Drawer ───────────────────
        SarthiHistorySideDrawer(
            visible = showHistoryDrawer,
            palette = palette,
            sessions = state.sessions,
            activeSessionId = state.activeSessionId,
            legacyNavinSessions = legacyNavinSessions,
            onNewChat = {
                if (onCustomNewChat != null) onCustomNewChat() else vm.startNewChat()
            },
            onSelectSession = { vm.resumeSession(it) },
            onDeleteSession = { vm.deleteSession(it) },
            onSelectLegacyNavinSession = onSelectLegacyNavinSession,
            onDeleteLegacyNavinSession = onDeleteLegacyNavinSession,
            onDismiss = { showHistoryDrawer = false }
        )
    }
}

@Composable
private fun SarthiOfficialHeader(
    palette: SarthiPalette,
    title: String,
    language: SarthiLanguage,
    showLanguageMenu: Boolean,
    isAudioActive: Boolean,
    onBack: () -> Unit,
    onToggleLanguageMenu: () -> Unit,
    onSelectLanguage: (SarthiLanguage) -> Unit,
    onVoiceToggle: () -> Unit,
    onOpenHistory: () -> Unit,
    onToggleTheme: () -> Unit,
    hasBottomSwitch: Boolean = false
) {
    // Subtle pulsing green online dot
    val pulseTransition = rememberInfiniteTransition(label = "online_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse_alpha"
    )

    Surface(
        color = palette.headerSurface,
        shadowElevation = if (hasBottomSwitch) 0.dp else 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("sarthi_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "પાછા જાઓ",
                        tint = palette.primaryOnDarkSafe
                    )
                }

                com.example.ui.ai.NavinAiLogo(
                    size = 30.dp,
                    primaryColor = com.example.ui.ai.NavinAiStarForestGreen,
                    accentColor = com.example.ui.ai.NavinAiStarRoyalGold,
                    contentDescription = title
                )
                Spacer(Modifier.width(7.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            fontFamily = HeaderEnglishSansFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .alpha(pulseAlpha)
                                .clip(CircleShape)
                                .background(palette.statusGreen)
                        )
                    }
                    Text(
                        text = "ગુજરાત વન વિભાગ • AI સહાયક",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 10.sp,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 1. Language selector pill
                Box {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = palette.surfaceElevated,
                        border = BorderStroke(1.dp, palette.accentGold.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onToggleLanguageMenu)
                            .testTag("sarthi_header_lang_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = when (language) {
                                    SarthiLanguage.GUJARATI -> "ગુજ"
                                    SarthiLanguage.HINDI -> "हिन्"
                                    SarthiLanguage.ENGLISH -> "EN"
                                },
                                fontFamily = if (language == SarthiLanguage.ENGLISH) HeaderEnglishSansFamily else NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                color = palette.primaryOnDarkSafe
                            )
                            Icon(
                                Icons.Filled.ArrowDropDown,
                                contentDescription = "ભાષા પસંદ કરો",
                                tint = palette.primaryOnDarkSafe,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showLanguageMenu,
                        onDismissRequest = onToggleLanguageMenu,
                        containerColor = palette.cardSurface
                    ) {
                        SarthiLanguage.entries.forEach { lang ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = lang.labelNative,
                                            fontFamily = if (lang == SarthiLanguage.ENGLISH) HeaderEnglishSansFamily else NotoSansGujaratiFontFamily,
                                            fontWeight = if (lang == language) FontWeight.Bold else FontWeight.Normal,
                                            color = palette.textPrimary
                                        )
                                        if (lang == language) {
                                            Icon(Icons.Filled.Check, contentDescription = null, tint = palette.accentGold, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                },
                                onClick = { onSelectLanguage(lang) }
                            )
                        }
                    }
                }

                // 2. Live Voice / Audio mode toggle
                IconButton(
                    onClick = onVoiceToggle,
                    modifier = Modifier.testTag("sarthi_header_voice_btn")
                ) {
                    Icon(
                        imageVector = if (isAudioActive) Icons.Filled.GraphicEq else Icons.Outlined.HeadsetMic,
                        contentDescription = "લાઈવ વોઈસ મોડ",
                        tint = if (isAudioActive) palette.accentGold else palette.primaryOnDarkSafe,
                        modifier = Modifier.size(21.dp)
                    )
                }

                // 3. Chat History drawer button
                IconButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.testTag("sarthi_header_history_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = "ચેટ હિસ્ટ્રી",
                        tint = palette.primaryOnDarkSafe,
                        modifier = Modifier.size(21.dp)
                    )
                }

                // 4. Dark/Light theme toggle
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.testTag("sarthi_header_theme_btn")
                ) {
                    Icon(
                        imageVector = if (palette.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = if (palette.isDark) "લાઈટ મોડ" else "ડાર્ક મોડ",
                        tint = if (palette.isDark) palette.accentGold else palette.primaryOnDarkSafe,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = palette.accentGold.copy(alpha = 0.35f))
        }
    }
}

@Composable
private fun SarthiWelcomeHome(
    palette: SarthiPalette,
    welcomeHeadline: String,
    onModuleClick: (SarthiQuickCard) -> Unit,
    onQuickPromptClick: (SarthiQuickPromptRow) -> Unit
) {
    val rowState = rememberLazyListState()
    val snapBehavior = rememberSnapFlingBehavior(lazyListState = rowState)
    val activeDotIndex by remember {
        derivedStateOf { rowState.firstVisibleItemIndex.coerceIn(0, SARTHI_QUICK_CARDS.lastIndex) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Minimal Official Welcome Hero Section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            com.example.ui.ai.NavinAiLogo(
                size = 58.dp,
                primaryColor = com.example.ui.ai.NavinAiStarForestGreen,
                accentColor = com.example.ui.ai.NavinAiStarRoyalGold,
                glowAlpha = 0.16f,
                contentDescription = "Navin AI"
            )

            Text(
                text = welcomeHeadline,
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 24.5.sp,
                color = palette.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "નીચેનામાંથી વિષય પસંદ કરો અથવા સીધો પ્રશ્ન લખો / બોલો.",
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 12.5.sp,
                color = palette.textMuted,
                textAlign = TextAlign.Center
            )

            // Subtle Heritage Gold divider line (#B0892B)
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .width(72.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(palette.accentGold)
            )
        }

        // Single-Row Horizontal Scrollable Strip of 8 Core Modules
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "મુખ્ય વિષયો (8 મોડ્યુલ)",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = palette.primaryOnDarkSafe
                )
                Text(
                    text = "સ્વાઇપ કરો →",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 11.sp,
                    color = palette.textMuted
                )
            }

            LazyRow(
                state = rowState,
                flingBehavior = snapBehavior,
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sarthi_modules_horizontal_strip")
            ) {
                items(SARTHI_QUICK_CARDS, key = { it.id }) { card ->
                    val topBarColor = if (card.accentIsGold) palette.accentGold else palette.primaryOnDarkSafe
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.cardSurface,
                        border = BorderStroke(1.dp, palette.border),
                        shadowElevation = if (palette.isDark) 0.dp else 2.dp,
                        modifier = Modifier
                            .width(150.dp)
                            .height(126.dp)
                            .clickable { onModuleClick(card) }
                            .testTag("sarthi_quick_card_${card.id}")
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Top thin gold/green accent bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.5.dp)
                                    .background(topBarColor)
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(topBarColor.copy(alpha = if (palette.isDark) 0.18f else 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = card.icon,
                                        contentDescription = card.title,
                                        tint = topBarColor,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = card.title,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        lineHeight = 16.sp,
                                        color = palette.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = card.subtitle,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 10.sp,
                                        color = palette.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Minimal horizontal scroll indicator dots
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SARTHI_QUICK_CARDS.indices.forEach { idx ->
                    val active = idx == activeDotIndex
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(5.dp)
                            .width(if (active) 16.dp else 5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (active) palette.accentGold
                                else palette.textMuted.copy(alpha = 0.28f)
                            )
                    )
                }
            }
        }

        // Quick Official Prompts ("ઝડપી પ્રશ્નો") — 3 full-width rows with chevron
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "ઝડપી પ્રશ્નો",
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = palette.primaryOnDarkSafe
            )
            SARTHI_QUICK_PROMPTS.forEach { row ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.cardSurface,
                    border = BorderStroke(1.dp, palette.border),
                    shadowElevation = if (palette.isDark) 0.dp else 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clickable { onQuickPromptClick(row) }
                        .testTag("sarthi_${row.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(palette.accentGold)
                        )
                        Text(
                            text = row.promptText,
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = palette.accentGold,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SarthiUserBubble(palette: SarthiPalette, message: SarthiMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            color = palette.userBubbleBg,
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
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 11.sp,
                            color = SarthiGoldBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = message.text,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = palette.userBubbleText
                )
            }
        }
    }
}

@Composable
private fun SarthiAiResponseCard(
    palette: SarthiPalette,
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
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp),
            color = if (message.isError) Color(0xFFFFF7ED) else palette.cardSurface,
            border = BorderStroke(1.dp, if (message.isError) Color(0xFFF59E0B).copy(alpha = 0.5f) else palette.border),
            shadowElevation = if (palette.isDark) 0.dp else 1.dp,
            modifier = Modifier.fillMaxWidth(0.95f)
        ) {
            Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                // Subtle #B0892B Heritage Gold left border
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .fillMaxHeight()
                        .background(if (message.isError) Color(0xFFD97706) else palette.accentGold)
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        com.example.ui.ai.NavinAiLogo(
                            size = 22.dp,
                            primaryColor = com.example.ui.ai.NavinAiStarForestGreen,
                            accentColor = com.example.ui.ai.NavinAiStarRoyalGold,
                            contentDescription = null
                        )
                        Text(
                            text = message.modelLabel.ifBlank { "Google Gemini" },
                            fontFamily = HeaderEnglishSansFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = palette.primaryOnDarkSafe
                        )
                        if (message.webSearchUsed) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFFDCFCE7)
                            ) {
                                Text(
                                    text = "વેબ સ્ત્રોત",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF166534),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    if (message.isStreaming && message.text.isBlank()) {
                        SarthiTypingIndicator(palette = palette)
                    } else {
                        Text(
                            text = if (message.isStreaming) "${message.text} ▍" else message.text,
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                            color = if (message.isError) Color(0xFF92400E) else palette.textPrimary
                        )
                    }

                    if (message.sources.isNotEmpty()) {
                        HorizontalDivider(color = palette.border)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "સંદર્ભ સ્ત્રોતો:",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = palette.primaryOnDarkSafe
                            )
                            message.sources.take(4).forEach { src ->
                                Text(
                                    text = "↗ ${src.title}",
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontSize = 11.5.sp,
                                    color = if (palette.isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8),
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
        }

        // Action Bar: કોપી, શેર, ફરી બનાવો, સાંભળો
        if (!message.isStreaming && message.text.isNotBlank()) {
            Row(
                modifier = Modifier.padding(start = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SarthiActionChip(palette, "કોપી", Icons.Outlined.ContentCopy, onCopy, "sarthi_action_copy")
                SarthiActionChip(palette, "શેર", Icons.Outlined.Share, onShare, "sarthi_action_share")
                SarthiActionChip(
                    palette = palette,
                    label = "ફરી બનાવો",
                    icon = Icons.Outlined.Refresh,
                    onClick = { if (isRegenerateEnabled) onRegenerate() },
                    tag = "sarthi_action_regenerate"
                )
                SarthiActionChip(
                    palette = palette,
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
private fun SarthiTypingIndicator(palette: SarthiPalette) {
    val transition = rememberInfiniteTransition(label = "typing_dots")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        repeat(3) { index ->
            val offsetAlpha by transition.animateFloat(
                initialValue = 0.28f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(550, delayMillis = index * 160, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot_$index"
            )
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .scale(0.8f + (offsetAlpha * 0.25f))
                    .alpha(offsetAlpha)
                    .clip(CircleShape)
                    .background(palette.accentGold)
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = "જવાબ તૈયાર થઈ રહ્યો છે...",
            fontFamily = NotoSansGujaratiFontFamily,
            fontSize = 12.sp,
            color = palette.textMuted
        )
    }
}

@Composable
private fun SarthiActionChip(
    palette: SarthiPalette,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    tag: String,
    highlighted: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (highlighted) palette.primary else palette.cardSurface,
        border = BorderStroke(
            0.8.dp,
            if (highlighted) palette.primary else palette.border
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
                tint = if (highlighted) SarthiGoldBright else palette.primaryOnDarkSafe,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (highlighted) Color.White else palette.textPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SarthiFloatingComposer(
    palette: SarthiPalette,
    inputText: String,
    isGenerating: Boolean,
    isVoiceRecording: Boolean,
    webSearchEnabled: Boolean,
    isLoadingAttachment: Boolean,
    pendingAttachment: SarthiAttachment?,
    showAttachMenu: Boolean,
    onInputChange: (String) -> Unit,
    onToggleAttachMenu: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickDocument: () -> Unit,
    onPickGpsLocation: () -> Unit,
    onClearAttachment: () -> Unit,
    onToggleWebSearch: () -> Unit,
    onMicClick: () -> Unit,
    onSendOrStop: () -> Unit
) {
    val micPulse = rememberInfiniteTransition(label = "mic_pulse")
    val micScale by micPulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "mic_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.background)
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Pending attachment or loading pill
        if (isLoadingAttachment) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.cardSurface,
                border = BorderStroke(1.dp, palette.accentGold.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = palette.primaryOnDarkSafe)
                    Text("જોડાણ તૈયાર થઈ રહ્યું છે...", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.sp, color = palette.textPrimary)
                }
            }
        } else pendingAttachment?.let { att ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.cardSurface,
                border = BorderStroke(1.dp, palette.accentGold.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = when (att.kind) {
                            SarthiAttachmentKind.IMAGE -> Icons.Outlined.Image
                            SarthiAttachmentKind.LOCATION -> Icons.Outlined.LocationOn
                            else -> Icons.Outlined.Description
                        },
                        contentDescription = null,
                        tint = palette.accentGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${att.kind.labelGu}: ${att.displayName}",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 12.sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    IconButton(onClick = onClearAttachment) {
                        Icon(Icons.Filled.Close, contentDescription = "હટાવો", modifier = Modifier.size(16.dp), tint = palette.textMuted)
                    }
                }
            }
        }

        if (webSearchEnabled) {
            Surface(
                shape = RoundedCornerShape(50),
                color = palette.primaryOnDarkSafe.copy(alpha = 0.14f),
                border = BorderStroke(0.8.dp, palette.primaryOnDarkSafe.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Outlined.Language, contentDescription = null, tint = palette.primaryOnDarkSafe, modifier = Modifier.size(13.dp))
                    Text(
                        text = "વેબ સર્ચ ચાલુ છે",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.primaryOnDarkSafe
                    )
                }
            }
        }

        // Main Floating Pill Composer Container
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = palette.cardSurface,
            border = BorderStroke(1.dp, palette.border),
            shadowElevation = if (palette.isDark) 4.dp else 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // "+" Attachment popup menu (ફોટો, PDF/ડોક્યુમેન્ટ, GPS લોકેશન)
                Box {
                    IconButton(
                        onClick = onToggleAttachMenu,
                        modifier = Modifier.testTag("sarthi_attach_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "ફાઈલ અથવા GPS જોડો",
                            tint = palette.primaryOnDarkSafe
                        )
                    }
                    DropdownMenu(
                        expanded = showAttachMenu,
                        onDismissRequest = onToggleAttachMenu,
                        containerColor = palette.cardSurface
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = palette.primaryOnDarkSafe) },
                            text = { Text("ફોટો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Medium, color = palette.textPrimary) },
                            onClick = onPickPhoto
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null, tint = palette.accentGold) },
                            text = { Text("PDF/ડોક્યુમેન્ટ", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Medium, color = palette.textPrimary) },
                            onClick = onPickDocument
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.MyLocation, contentDescription = null, tint = palette.statusGreen) },
                            text = { Text("GPS લોકેશન", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Medium, color = palette.textPrimary) },
                            onClick = onPickGpsLocation
                        )
                    }
                }

                // Input Field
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
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 13.5.sp,
                            color = palette.textMuted.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        textStyle = TextStyle(
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = palette.textPrimary
                        ),
                        cursorBrush = SolidColor(palette.primaryOnDarkSafe),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { onSendOrStop() }),
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sarthi_chat_input")
                    )
                }

                // Web Search Toggle (Globe)
                IconButton(
                    onClick = onToggleWebSearch,
                    modifier = Modifier.testTag("sarthi_web_search_toggle")
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (webSearchEnabled) palette.primary else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Language,
                            contentDescription = if (webSearchEnabled) "વેબ સર્ચ બંધ કરો" else "વેબ સર્ચ ચાલુ કરો",
                            tint = if (webSearchEnabled) SarthiGoldBright else palette.textMuted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Voice Mic button with subtle pulsing animation when recording
                IconButton(
                    onClick = onMicClick,
                    modifier = Modifier.testTag("sarthi_mic_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .scale(if (isVoiceRecording) micScale else 1f)
                            .clip(CircleShape)
                            .background(if (isVoiceRecording) Color(0xFFDC2626).copy(alpha = 0.16f) else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isVoiceRecording) Icons.Filled.Mic else Icons.Outlined.Mic,
                            contentDescription = "અવાજથી લખો",
                            tint = if (isVoiceRecording) Color(0xFFDC2626) else palette.primaryOnDarkSafe,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Circular Forest Green Send Button (#1B4332)
                IconButton(
                    onClick = onSendOrStop,
                    modifier = Modifier.testTag("sarthi_send_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isGenerating -> Color(0xFFB91C1C)
                                    inputText.isNotBlank() || pendingAttachment != null -> palette.primary
                                    else -> palette.primary.copy(alpha = 0.55f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isGenerating) Icons.Filled.Stop else Icons.AutoMirrored.Filled.Send,
                            contentDescription = if (isGenerating) "રોકો" else "મોકલો",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Navin AI", text))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Navin AI જવાબ શેર કરો"))
    }
}

private fun stripFormattingForSpeech(raw: String): String = raw
    .replace(Regex("[*#`~_]+"), "")
    .replace(Regex("\\s+"), " ")
    .trim()
