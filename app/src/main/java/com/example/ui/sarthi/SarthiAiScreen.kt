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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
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
    welcomeHeadline: String = "નમસ્તે! હું Navin AI છું",
    showScenicSilhouettes: Boolean = false,
    legacyNavinSessions: List<com.example.ui.ai.NavinAiChatSessionRecord> = emptyList(),
    onSelectLegacyNavinSession: (com.example.ui.ai.NavinAiChatSessionRecord) -> Unit = {},
    onDeleteLegacyNavinSession: (String) -> Unit = {},
    modeSwitchBar: (@Composable (SarthiPalette) -> Unit)? = null,
    customBody: (@Composable (SarthiPalette) -> Unit)? = null,
    onCustomBodyBack: (() -> Unit)? = null,
    onCustomNewChat: (() -> Unit)? = null,
    onInterceptCommand: ((String) -> Boolean)? = null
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
                    val handled = onInterceptCommand?.invoke(spoken) == true
                    if (!handled) {
                        vm.sendMessage(spoken, fieldSummaryHint)
                    }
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

    val backgroundBrush = remember(palette.isDark) {
        if (palette.isDark) {
            Brush.verticalGradient(listOf(palette.background, palette.background))
        } else {
            Brush.verticalGradient(listOf(Color(0xFFF5F3EC), Color(0xFFEEECE2)))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            // ─── 1. Light Forest Green (#3E7A5D) Navin AI Header ────────────────
            Surface(
                color = Color(0xFF3E7A5D),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showHistoryDrawer = true },
                            modifier = Modifier.testTag("navin_header_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = "મેનુ અને ચેટ હિસ્ટ્રી",
                                tint = Color.White,
                                modifier = Modifier.size(25.dp)
                            )
                        }

                        com.example.ui.ai.NavinAiLogo(
                            size = 28.dp,
                            primaryColor = Color.White,
                            accentColor = Color(0xFFEBD17E),
                            contentDescription = headerTitle
                        )
                        Spacer(Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = headerTitle,
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                lineHeight = 22.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "આપનો ડિજિટલ સહાયક",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                color = Color(0xFFF5F3EC).copy(alpha = 0.92f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = {
                                if (onCustomNewChat != null) onCustomNewChat() else vm.startNewChat()
                            },
                            modifier = Modifier.testTag("navin_header_new_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddComment,
                                contentDescription = "નવી ચેટ",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.img_gfd_official_logo),
                            contentDescription = "ગુજરાત વન વિભાગ",
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(Color(0xFFB58D31))
                    )
                }
            }

            // Segmented Mode Switch flush under header: LEFT = "સામાન્ય ચેટ" (default active) | RIGHT = "સ્માર્ટ એજન્ટ"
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
            // ─── 2. Clean Full-Screen Chat Area / Center Greeting ───────────────
            if (state.messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF143627),
                        border = BorderStroke(2.dp, Color(0xFFB58D31)),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            com.example.ui.ai.NavinAiLogo(
                                size = 36.dp,
                                primaryColor = Color.White,
                                accentColor = Color(0xFFEBD17E),
                                contentDescription = headerTitle
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = welcomeHeadline,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        color = if (palette.isDark) palette.textPrimary else Color(0xFF143627),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "બોલીને કે લખીને ટોર્ચ, કોલ, એપ નિયંત્રણ, લાઈવ હાજરી, પેટ્રોલિંગ અને AI સહાય મેળવો",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = if (palette.isDark) palette.textMuted else Color(0xFF3E5A4C),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(18.dp))
                    val quickCommands = listOf(
                        "ટોર્ચ ચાલુ કરો" to Icons.Outlined.FlashlightOn,
                        "ઇગલમાં કોલ કરો" to Icons.Outlined.Call,
                        "આજે કોણ હાજર છે?" to Icons.Outlined.HowToReg,
                        "5:30 PM ઇગલ રિપોર્ટ તૈયાર કરો" to Icons.Outlined.Summarize,
                        "મારી આગામી નાઈટ ડ્યુટી ક્યારે છે?" to Icons.Outlined.NightsStay,
                        "નાઈટપત્રક ખોલો" to Icons.Outlined.OpenInNew
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        quickCommands.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { (cmdText, icon) ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (palette.isDark) palette.cardSurface else Color.White,
                                        border = BorderStroke(1.dp, Color(0xFFB58D31).copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                val handled = onInterceptCommand?.invoke(cmdText) == true
                                                if (!handled) vm.sendMessage(cmdText, fieldSummaryHint)
                                            }
                                            .testTag("navin_quick_cmd_${cmdText.hashCode()}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = Color(0xFF3E7A5D),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = cmdText,
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 12.sp,
                                                lineHeight = 16.sp,
                                                color = if (palette.isDark) palette.textPrimary else Color(0xFF143627),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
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

            // ─── 3. Clean Floating Bottom Composer Bar ───────────────────────────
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
                        val toSend = inputText.trim()
                        val handled = state.pendingAttachment == null &&
                            onInterceptCommand?.invoke(toSend) == true
                        if (!handled) {
                            vm.sendMessage(inputText, fieldSummaryHint)
                        }
                        inputText = ""
                    }
                }
            )
            }
        }

        // ─── 4. Left Hamburger Drawer (Language, Speech/Audio & History) ─────
        SarthiHistorySideDrawer(
            visible = showHistoryDrawer,
            palette = palette,
            sessions = state.sessions,
            activeSessionId = state.activeSessionId,
            legacyNavinSessions = legacyNavinSessions,
            language = state.settings.language,
            autoSpeakEnabled = state.settings.autoSpeakReplies,
            isSpeaking = speakingMessageId != null,
            onSelectLanguage = { lang ->
                vm.setLanguage(lang)
            },
            onToggleAutoSpeak = { enabled ->
                vm.updateSettings(state.settings.copy(autoSpeakReplies = enabled))
            },
            onOpenVoiceSheet = { showVoiceSheet = true },
            onStopSpeaking = {
                runCatching { ttsEngine?.stop() }
                speakingMessageId = null
            },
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
        color = Color.Transparent,
        shadowElevation = 0.dp,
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
                    size = 26.dp,
                    primaryColor = SarthiForestGreen,
                    contentDescription = title
                )
                Spacer(Modifier.width(9.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "આપનો ડિજિટલ સહાયક",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.sp,
                        color = SarthiRoyalGold,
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
            }
        }
    }
}

private data class GeneralChatTopicRow(
    val title: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val prompt: String
)

private val GENERAL_CHAT_TOPICS = listOf(
    GeneralChatTopicRow(
        title = "વન અને વન્યજીવ માહિતી",
        icon = Icons.Outlined.Park,
        prompt = "ગુજરાતના વનો અને મુખ્ય વન્યજીવો (એશિયાટિક સિંહ, દીપડો, હરણ, મોર) ના રહેઠાણ, સંરક્ષણ અને ફિલ્ડ મોનિટરિંગ વિશે સરળ ગુજરાતીમાં માહિતી આપો."
    ),
    GeneralChatTopicRow(
        title = "વન કાયદા અને નિયમો",
        icon = Icons.Outlined.Gavel,
        prompt = "વન્યજીવ સંરક્ષણ અધિનિયમ 1972 (WPA 1972) અને ભારતીય વન અધિનિયમ 1927 (IFA 1927) ની મુખ્ય કલમો અને નિયમો સરળ ગુજરાતીમાં સમજાવો."
    ),
    GeneralChatTopicRow(
        title = "જૈવ વિવિધતા",
        icon = Icons.Outlined.Eco,
        prompt = "ગુજરાતના જંગલોની જૈવ વિવિધતા, મહત્વપૂર્ણ વનસ્પતિઓ અને People's Biodiversity Register (PBR) ની માહિતી આપો."
    ),
    GeneralChatTopicRow(
        title = "કાર્યપદ્ધતિ / SOP",
        icon = Icons.Outlined.Description,
        prompt = "વન વિભાગની દૈનિક ફિલ્ડ કામગીરી માટે પેટ્રોલિંગ, પંચનામું, રેસ્ક્યૂ અને વોટર પોઈન્ટ તપાસની સત્તાવાર કાર્યપદ્ધતિ (SOP) જણાવો."
    ),
    GeneralChatTopicRow(
        title = "અન્ય સામાન્ય માહિતી",
        icon = Icons.Outlined.GridView,
        prompt = "ગુજરાત વન વિભાગની ફિલ્ડ ડ્યુટી, સ્ટાફ વ્યવસ્થાપન અને ઉપયોગી ડિજિટલ ટૂલ્સ વિશે સામાન્ય માર્ગદર્શન આપો."
    )
)

@Composable
private fun SarthiWelcomeHome(
    palette: SarthiPalette,
    onTopicPromptClick: (String) -> Unit
) {
    val cardBg = if (palette.isDark) palette.cardSurface else Color.White
    val borderColor = if (palette.isDark) palette.border else com.example.ui.ai.NavinCardBorder
    val titleColor = if (palette.isDark) palette.textPrimary else com.example.ui.ai.NavinDeepForestText
    val iconColor = if (palette.isDark) Color(0xFF74C69D) else com.example.ui.ai.NavinDeepForestIcon

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = cardBg,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = if (palette.isDark) 0.dp else 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(com.example.ui.ai.NavinDeepForestActive),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "i",
                            fontFamily = HeaderEnglishSansFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                    }
                    Text(
                        text = "તમે આ વિષયો વિશે પૂછી શકો છો:",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = titleColor
                    )
                }

                GENERAL_CHAT_TOPICS.forEachIndexed { index, topic ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onTopicPromptClick(topic.prompt) }
                            .padding(horizontal = 6.dp, vertical = 10.dp)
                            .testTag("general_chat_topic_$index"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = topic.icon,
                            contentDescription = topic.title,
                            tint = iconColor,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = topic.title,
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = titleColor,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = titleColor.copy(alpha = 0.72f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (index < GENERAL_CHAT_TOPICS.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.8.dp,
                            color = borderColor
                        )
                    }
                }
            }
        }
    }
}

private data class NavinQuickChipSpec(val label: String, val prompt: String)

private val NAVIN_DOCKED_CHIPS = listOf(
    NavinQuickChipSpec(
        label = "પંચનામું / POR ડ્રાફ્ટ",
        prompt = "ગુજરાત વન વિભાગના સત્તાવાર ફોર્મેટમાં પંચનામું / POR (Primary Offence Report) ડ્રાફ્ટ બનાવી આપો."
    ),
    NavinQuickChipSpec(
        label = "દૈનિક પેટ્રોલિંગ રિપોર્ટ",
        prompt = "આજની બીટ ફરજ માટે સત્તાવાર દૈનિક પેટ્રોલિંગ રિપોર્ટ તૈયાર કરી આપો."
    ),
    NavinQuickChipSpec(
        label = "નકશો / GPS લોકેશન",
        prompt = "ફિલ્ડ પેટ્રોલિંગ માટે GPS લોકેશન અને નકશાના કોઓર્ડિનેટ્સ નોંધવાની અને શેર કરવાની સત્તાવાર રીત જણાવો."
    ),
    NavinQuickChipSpec(
        label = "WPA 1972 / IFA 1927 કલમ",
        prompt = "વન્યજીવ સંરક્ષણ અધિનિયમ 1972 (WPA 1972) અને ભારતીય વન અધિનિયમ 1927 (IFA 1927) ની મુખ્ય કલમો અને સજાની જોગવાઈઓ સરળ ગુજરાતીમાં સમજાવો."
    )
)

@Composable
internal fun NavinAiDockedPromptChips(
    isEnabled: Boolean,
    onChipClick: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .padding(top = 4.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NAVIN_DOCKED_CHIPS.forEachIndexed { index, item ->
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White,
                border = BorderStroke(1.dp, SarthiBorderNeutral),
                shadowElevation = 1.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(enabled = isEnabled) { onChipClick(item.prompt) }
                    .testTag("navin_docked_chip_$index")
            ) {
                Text(
                    text = item.label,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = SarthiForestGreenSoft,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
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
    // Full-screen borderless AI reply directly on the clean screen background
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (message.webSearchUsed) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFFDCFCE7)
            ) {
                Text(
                    text = "વેબ સ્ત્રોત",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF166534),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        if (message.isStreaming && message.text.isBlank()) {
            SarthiTypingIndicator(palette = palette)
        } else {
            Text(
                text = if (message.isStreaming) "${message.text} ▍" else message.text,
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                color = if (message.isError) Color(0xFF92400E) else palette.textPrimary,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (message.sources.isNotEmpty()) {
            Column(
                modifier = Modifier.padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "સંદર્ભ સ્ત્રોતો:",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    color = palette.primaryOnDarkSafe
                )
                message.sources.take(4).forEach { src ->
                    Text(
                        text = "↗ ${src.title}",
                        fontFamily = HeaderEnglishSansFamily,
                        fontSize = 12.sp,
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

        // Borderless Action Bar: કોપી, શેર, ફરી બનાવો, સાંભળો
        if (!message.isStreaming && message.text.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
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
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(if (highlighted) com.example.ui.ai.NavinDeepForestActive else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlighted) Color.White else palette.textMuted,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            fontFamily = NotoSansGujaratiFontFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (highlighted) Color.White else palette.textMuted,
            maxLines = 1
        )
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
            .background(Color.Transparent)
            .padding(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 6.dp),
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

        // Main Floating Pill Composer Container (Matches official screenshots)
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = palette.cardSurface,
            border = BorderStroke(1.dp, if (palette.isDark) palette.border else com.example.ui.ai.NavinComposerBorder),
            shadowElevation = if (palette.isDark) 4.dp else 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // "+" Attachment popup menu (ફોટો, PDF/ડોક્યુમેન્ટ, GPS લોકેશન, વેબ સર્ચ)
                Box {
                    IconButton(
                        onClick = onToggleAttachMenu,
                        modifier = Modifier.testTag("sarthi_attach_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "ફાઈલ અથવા GPS જોડો",
                            tint = if (palette.isDark) Color(0xFF74C69D) else com.example.ui.ai.NavinDeepForestHeader,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showAttachMenu,
                        onDismissRequest = onToggleAttachMenu,
                        containerColor = palette.cardSurface
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = com.example.ui.ai.NavinDeepForestIcon) },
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
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Language, contentDescription = null, tint = if (webSearchEnabled) com.example.ui.ai.NavinDeepForestActive else palette.textMuted) },
                            text = {
                                Text(
                                    if (webSearchEnabled) "વેબ સર્ચ બંધ કરો" else "વેબ સર્ચ ચાલુ કરો",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textPrimary
                                )
                            },
                            onClick = {
                                onToggleAttachMenu()
                                onToggleWebSearch()
                            }
                        )
                    }
                }

                // Input Field
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp, max = 110.dp)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = "તમારો પ્રશ્ન અહીં લખો...",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 14.sp,
                            color = palette.textMuted.copy(alpha = 0.85f),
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
                        cursorBrush = SolidColor(com.example.ui.ai.NavinDeepForestActive),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { onSendOrStop() }),
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sarthi_chat_input")
                    )
                }

                // Light-green Circular Voice Mic button (#E5EDE2 bg, #0D4325 icon)
                IconButton(
                    onClick = onMicClick,
                    modifier = Modifier.testTag("sarthi_mic_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .scale(if (isVoiceRecording) micScale else 1f)
                            .clip(CircleShape)
                            .background(
                                if (isVoiceRecording) Color(0xFFDC2626).copy(alpha = 0.16f)
                                else com.example.ui.ai.NavinMicButtonBg
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isVoiceRecording) Icons.Filled.Mic else Icons.Outlined.Mic,
                            contentDescription = "અવાજથી લખો",
                            tint = if (isVoiceRecording) Color(0xFFDC2626) else com.example.ui.ai.NavinDeepForestHeader,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Circular solid Deep Forest Green Send Button (#00441B)
                IconButton(
                    onClick = onSendOrStop,
                    modifier = Modifier.testTag("sarthi_send_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (isGenerating) Color(0xFFB91C1C)
                                else com.example.ui.ai.NavinDeepForestActive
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
