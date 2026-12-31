package com.example.ui.ai

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.OfficerSession
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.LocationHelper
import com.example.util.NavinAiPdfExporter
import com.example.util.PhotoWatermarkHelper
import com.example.util.PhotoWatermarkMeta
import com.example.util.ReportAndExportEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class NavinAiMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val photoPath: String = "",
    val timestamp: String = DateTimeHelper.currentTime(),
    val isError: Boolean = false
)

private enum class NavinAiMode {
    GENERAL_CHAT,
    SMART_AGENT
}

private data class QuickPromptItem(
    val label: String,
    val prompt: String,
    val opensAttachMenu: Boolean = false
)

private val NAVIN_AI_QUICK_PROMPTS = listOf(
    QuickPromptItem(
        label = "દૈનિક રિપોર્ટ",
        prompt = "એપના લાઈવ ડેટા મુજબ આજનો સત્તાવાર દૈનિક રિપોર્ટ ગુજરાતીમાં વ્યવસ્થિત 6-ભાગના કાયદાકીય ફોર્મેટમાં તૈયાર કરી આપો."
    ),
    QuickPromptItem(
        label = "POR / પંચનામું",
        prompt = "ગુજરાત વન વિભાગ (જૂનાગઢ વન વિભાગ, ડુંગર દક્ષિણ રેન્જ, ખોડિયાર રાઉન્ડ, દુબડી બીટ) માટે લાગુ કલમો સહિત સત્તાવાર POR અરજી અને સ્થળ પંચનામાનો નમૂનો ગુજરાતીમાં તૈયાર કરી આપો."
    ),
    QuickPromptItem(
        label = "WPA 1972 કલમ",
        prompt = "વન્યજીવ (સંરક્ષણ) અધિનિયમ, 1972 (WPA 1972 તથા 2022 ના સુધારા) ની વન ગુના, શિકાર, અતિક્રમણ અને જપ્તી માટે મહત્વપૂર્ણ કલમો અને સજાની જોગવાઈઓ સત્તાવાર ગુજરાતીમાં સમજાવો."
    ),
    QuickPromptItem(
        label = "IFA 1927",
        prompt = "ભારતીય વન અધિનિયમ, 1927 (IFA 1927) ની કલમ 26, 33, 52, 64 અને 72 સહિત ગુજરાત વન નિયમોની મુખ્ય જોગવાઈઓ સત્તાવાર ગુજરાતીમાં સમજાવો."
    ),
    QuickPromptItem(
        label = "ફોટો/PDF તપાસ",
        prompt = "આ ફોટા અથવા PDF દસ્તાવેજનું ગુજરાત વન વિભાગની દ્રષ્ટિએ વિગતવાર કાયદાકીય વિશ્લેષણ અને ઓળખ આપો.",
        opensAttachMenu = true
    ),
    QuickPromptItem(
        label = "જપ્તી મેમો",
        prompt = "ગુજરાત વન વિભાગ માટે સત્તાવાર જપ્તી મેમો (Seizure Memo) નો સંપૂર્ણ નમૂનો લાગુ વન અધિનિયમ કલમો અને પંચોની સહીના ખાના સાથે ગુજરાતીમાં તૈયાર કરી આપો."
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NavinAiChatScreen(
    session: OfficerSession,
    messages: List<NavinAiMessage>,
    isSending: Boolean,
    @Suppress("UNUSED_PARAMETER") todayStatsHint: String = "",
    onSendMessage: (
        text: String,
        photoPath: String,
        bitmap: Bitmap?,
        pdfBase64: String?,
        pdfDisplayName: String
    ) -> Unit,
    onClearChat: () -> Unit,
    onRestoreMessages: (List<NavinAiMessage>) -> Unit = {},
    onAgentExchange: (userCommand: String, confirmationReply: String) -> Unit = { _, _ -> },
    onNavigateFromAgent: (routeKey: String) -> Unit = {},
    onSaveReplyToDiary: (String) -> Unit = {},
    onAddTaskFromAgent: (String) -> Unit = {},
    onShowMessage: (String) -> Unit,
    onOpenSettings: () -> Unit = {},
    showEmbeddedHeader: Boolean = true,
    showModeSwitch: Boolean = true,
    canvasBg: Color = NavinAiCanvasBg,
    onGlobeClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var activeSessionId by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var activeMode by remember { mutableStateOf(NavinAiMode.SMART_AGENT) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showHeaderMoreMenu by remember { mutableStateOf(false) }
    var savedSessions by remember { mutableStateOf<List<NavinAiChatSessionRecord>>(emptyList()) }

    var inputText by remember { mutableStateOf("") }
    var attachedPhotoPath by remember { mutableStateOf("") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var attachedPdfBase64 by remember { mutableStateOf<String?>(null) }
    var attachedPdfName by remember { mutableStateOf("") }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var showAttachMenu by remember { mutableStateOf(false) }

    val shortBeat = remember(session.assignedBeat) {
        session.assignedBeat.substringBefore(" (").trim().ifBlank { "દુબડી બીટ" }
    }
    val officerDisplayName = remember(session.displayName) {
        session.displayName.trim().ifBlank { "N.K. Chaudhari" }
    }

    LaunchedEffect(Unit) {
        savedSessions = withContext(Dispatchers.IO) {
            NavinAiChatHistoryStore.loadSessions(context)
        }
    }

    LaunchedEffect(messages) {
        if (messages.isNotEmpty()) {
            val stamp = "${DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso())} • ${DateTimeHelper.currentTime()}"
            savedSessions = withContext(Dispatchers.IO) {
                NavinAiChatHistoryStore.saveSession(context, activeSessionId, messages, stamp)
            }
        }
    }

    LaunchedEffect(messages.size, isSending) {
        val targetIndex = if (messages.isNotEmpty()) messages.size - 1 + (if (isSending) 1 else 0) else 0
        if (targetIndex > 0) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    suspend fun buildWatermarkMeta(): PhotoWatermarkMeta {
        val coord = if (LocationHelper.hasLocationPermission(context)) {
            LocationHelper.getCurrentLocation(context)
        } else null
        return PhotoWatermarkMeta(
            date = DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso()),
            time = DateTimeHelper.currentTime(),
            latitude = coord?.latitude ?: 0.0,
            longitude = coord?.longitude ?: 0.0,
            beatName = session.assignedBeat,
            staffName = officerDisplayName
        )
    }

    suspend fun attachSavedPhoto(savedPath: String?) {
        if (savedPath.isNullOrBlank()) return
        val bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(savedPath) }
        if (bmp != null) {
            attachedPhotoPath = savedPath
            attachedBitmap = bmp
            attachedPdfBase64 = null
            attachedPdfName = ""
            onShowMessage("ફોટો જોડવામાં આવ્યો છે. હવે પ્રશ્ન લખો અથવા સીધું મોકલો.")
        } else {
            onShowMessage("ફોટો વાંચવામાં ભૂલ આવી.")
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val file = pendingCameraFile
        if (ok && file != null && file.exists()) {
            scope.launch {
                val meta = buildWatermarkMeta()
                val stamped = withContext(Dispatchers.IO) {
                    PhotoWatermarkHelper.stampWatermarkOnExistingFile(context, file.absolutePath, meta)
                }
                attachSavedPhoto(stamped)
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val meta = buildWatermarkMeta()
                val stamped = withContext(Dispatchers.IO) {
                    PhotoWatermarkHelper.saveWatermarkedPhotoFromUri(context, uri, meta)
                }
                attachSavedPhoto(stamped)
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: error("ફાઈલ વાંચી શકાઈ નથી.")
                        if (bytes.size > 4 * 1024 * 1024) {
                            error("ડોક્યુમેન્ટ સાઈઝ 4 MB થી ઓછી હોવી જોઈએ.")
                        }
                        val name = queryFileDisplayName(context, uri) ?: "document.pdf"
                        Pair(name, Base64.encodeToString(bytes, Base64.NO_WRAP))
                    }
                }
                result.onSuccess { (name, b64) ->
                    attachedPdfBase64 = b64
                    attachedPdfName = name
                    attachedPhotoPath = ""
                    attachedBitmap = null
                    onShowMessage("ડોક્યુમેન્ટ જોડાઈ ગયું: $name")
                }.onFailure { err ->
                    onShowMessage(err.message ?: "ડોક્યુમેન્ટ જોડવામાં ભૂલ આવી.")
                }
            }
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val name = queryFileDisplayName(context, uri) ?: "video.mp4"
            inputText = if (inputText.isBlank()) {
                "વિડિઓ સંદર્ભ: $name — આ વિડિઓ બાબતે સત્તાવાર કાયદાકીય નોંધ / રિપોર્ટ ડ્રાફ્ટ તૈયાર કરો."
            } else inputText
            onShowMessage("વિડિઓ પસંદ થયો ($name). ઝડપી વિશ્લેષણ માટે તેનો સ્ક્રીનશોટ/ફોટો પણ જોડી શકો છો.")
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                inputText = if (inputText.isBlank()) spoken else "${inputText.trimEnd()} $spoken"
            }
        }
    }

    fun launchGujaratiVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "gu-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "gu-IN")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Navin AI ને ગુજરાતીમાં બોલો...")
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            onShowMessage("આ ફોનમાં ગુજરાતી વૉઇસ ટાઇપિંગ સેવા ઉપલબ્ધ નથી.")
        }
    }

    fun startNewChat() {
        activeSessionId = UUID.randomUUID().toString()
        attachedPhotoPath = ""
        attachedBitmap = null
        attachedPdfBase64 = null
        attachedPdfName = ""
        onClearChat()
        onShowMessage("નવી ચેટ શરૂ થઈ ગઈ.")
    }

    fun submitCurrentMessage() {
        val text = inputText.trim()
        val hasAttachment = attachedBitmap != null || !attachedPdfBase64.isNullOrBlank()
        if ((text.isEmpty() && !hasAttachment) || isSending) return

        // Instant app-command execution stays active in Smart Agent mode
        if (!hasAttachment && activeMode == NavinAiMode.SMART_AGENT) {
            val instant = NavinAiAgentRouter.detectInstantAction(text)
            if (instant != null) {
                inputText = ""
                when (instant) {
                    is NavinAiAgentAction.SaveToDiary -> {
                        onSaveReplyToDiary(instant.noteText)
                        onAgentExchange(
                            text,
                            "> ડાયરીમાં નોંધ સેવ થઈ\n• વિગત: ${instant.noteText}\nપરિણામ / નિષ્કર્ષ: તમારી આજની દૈનિક ડાયરીમાં નોંધ ઉમેરાઈ ગઈ છે."
                        )
                    }
                    is NavinAiAgentAction.AddTask -> {
                        onAddTaskFromAgent(instant.taskTitle)
                        onAgentExchange(
                            text,
                            "> ટાસ્ક ઉમેરાઈ ગયો\n• કામ: ${instant.taskTitle}\nપરિણામ / નિષ્કર્ષ: ટાસ્ક મેનેજરમાં નવું કામ નોંધાઈ ગયું છે."
                        )
                    }
                    is NavinAiAgentAction.Navigate -> {
                        onAgentExchange(
                            text,
                            "> સ્ક્રીન ખુલી રહી છે\n• વિભાગ: ${instant.labelGu}\nપરિણામ / નિષ્કર્ષ: '${instant.labelGu}' વિભાગ ખોલવામાં આવ્યો છે."
                        )
                        onShowMessage("${instant.labelGu} ખોલાઈ રહ્યું છે...")
                        onNavigateFromAgent(instant.routeKey)
                    }
                }
                return
            }
        }

        onSendMessage(text, attachedPhotoPath, attachedBitmap, attachedPdfBase64, attachedPdfName)
        inputText = ""
        attachedPhotoPath = ""
        attachedBitmap = null
        attachedPdfBase64 = null
        attachedPdfName = ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
    ) {
        // 1. Clean Top Header (hidden when embedded under the single unified Navin AI header)
        if (showEmbeddedHeader) {
        Surface(color = HeaderDeepGreen, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NavinAiLogoOnDark(size = 30.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Navin AI",
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$shortBeat • કાયદા અને ફિલ્ડ સહાયક",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = HeroPillGoldBg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Rounded 'લાઈવ' Voice Pill
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable(
                                enabled = !isSending,
                                role = Role.Button,
                                onClick = { launchGujaratiVoice() }
                            )
                            .testTag("navin_ai_live_voice_pill"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, HeroPillGoldBg.copy(alpha = 0.72f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Mic,
                                    contentDescription = "લાઈવ વૉઇસ",
                                    tint = HeroPillGoldBg,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "લાઈવ",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // History Button
                    IconButton(
                        onClick = {
                            scope.launch {
                                savedSessions = withContext(Dispatchers.IO) {
                                    NavinAiChatHistoryStore.loadSessions(context)
                                }
                                showHistorySheet = true
                            }
                        },
                        modifier = Modifier.testTag("navin_ai_history_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = "હિસ્ટ્રી",
                            tint = Color.White
                        )
                    }

                    // More (⋮) Menu: New Chat & Settings
                    Box {
                        IconButton(
                            onClick = { showHeaderMoreMenu = true },
                            modifier = Modifier.testTag("navin_ai_more_menu_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "વધુ વિકલ્પો",
                                tint = Color.White
                            )
                        }
                        DropdownMenu(
                            expanded = showHeaderMoreMenu,
                            onDismissRequest = { showHeaderMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "નવી ચેટ શરૂ કરો",
                                        fontFamily = GujaratiFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        color = HeaderDeepGreen
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.AddComment,
                                        contentDescription = null,
                                        tint = HeaderDeepGreen
                                    )
                                },
                                onClick = {
                                    showHeaderMoreMenu = false
                                    startNewChat()
                                },
                                modifier = Modifier.testTag("navin_ai_new_chat_btn")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "API અને સેટિંગ્સ",
                                        fontFamily = GujaratiFontFamily,
                                        color = HeaderDeepGreen
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Settings,
                                        contentDescription = null,
                                        tint = HeaderDeepGreen
                                    )
                                },
                                onClick = {
                                    showHeaderMoreMenu = false
                                    onOpenSettings()
                                }
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(HeaderRoyalGold)
                )
            }
        }
        }

        // 2. Two Large Pill Mode Toggle Buttons (hidden when embedded under the single unified switch)
        if (showModeSwitch) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ModeTogglePill(
                label = "સામાન્ય ચેટ",
                selected = activeMode == NavinAiMode.GENERAL_CHAT,
                icon = { isSelected ->
                    Icon(
                        imageVector = if (isSelected) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                        contentDescription = null,
                        tint = if (isSelected) Color.White else HeaderDeepGreen,
                        modifier = Modifier.size(16.dp)
                    )
                },
                testTag = "navin_ai_mode_general",
                onClick = { activeMode = NavinAiMode.GENERAL_CHAT },
                modifier = Modifier.weight(1f)
            )
            ModeTogglePill(
                label = "સ્માર્ટ એજન્ટ",
                selected = activeMode == NavinAiMode.SMART_AGENT,
                icon = { isSelected ->
                    if (isSelected) {
                        NavinAiLogoOnDark(size = 18.dp, contentDescription = null)
                    } else {
                        NavinAiLogo(
                            size = 18.dp,
                            primaryColor = HeaderDeepGreen,
                            accentColor = HeaderRoyalGold,
                            contentDescription = null
                        )
                    }
                },
                testTag = "navin_ai_mode_agent",
                onClick = { activeMode = NavinAiMode.SMART_AGENT },
                modifier = Modifier.weight(1f)
            )
        }
        }

        // 3. Quick Chips (hidden when embedded in the clean minimal Navin AI screen)
        if (showEmbeddedHeader || showModeSwitch) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NAVIN_AI_QUICK_PROMPTS.forEachIndexed { index, item ->
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            enabled = !isSending,
                            role = Role.Button
                        ) {
                            if (item.opensAttachMenu) {
                                showAttachMenu = true
                            } else {
                                onSendMessage(item.prompt, "", null, null, "")
                            }
                        }
                        .testTag("navin_ai_quick_prompt_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White,
                        border = BorderStroke(1.dp, NavinAiChipBorder),
                        shadowElevation = 1.dp
                    ) {
                        Text(
                            text = item.label,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = HeaderDeepGreen,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
        }

        // 4. Messages Area OR Centered Clean Welcome Screen
        if (messages.isEmpty() && !isSending) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                NavinAiCenteredWelcome(
                    officerName = officerDisplayName,
                    isEnabled = !isSending,
                    onAgentPromptClick = { prompt ->
                        if (!isSending) {
                            onSendMessage(prompt, "", null, null, "")
                        }
                    }
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    NavinAiMessageBubble(
                        message = msg,
                        onCopy = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(
                                ClipData.newPlainText("Navin AI", stripRawMarkdownForCopy(msg.text))
                            )
                            onShowMessage("જવાબ કોપી થઈ ગયો.")
                        },
                        onCall = {
                            val extractedPhone = extractPhoneNumber(msg.text)
                                .ifBlank { session.foresterPhone.trim() }
                                .ifBlank { session.rfoPhone.trim() }
                            ReportAndExportEngine.openPhoneDialer(context, extractedPhone)
                        },
                        onWhatsApp = {
                            ReportAndExportEngine.openWhatsAppShare(context, stripRawMarkdownForCopy(msg.text))
                        },
                        onDownloadPdf = {
                            val stamp = "${DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso())} ${DateTimeHelper.currentTime()}"
                            val res = NavinAiPdfExporter.exportAndShareReplyPdf(
                                context = context,
                                title = msg.text.lineSequence().firstOrNull()?.take(48) ?: "Navin AI Draft",
                                bodyText = msg.text,
                                officerName = officerDisplayName,
                                beatName = session.assignedBeat,
                                dateTime = stamp
                            )
                            res.onSuccess {
                                onShowMessage("A4 કાયદાકીય PDF તૈયાર થઈ ગઈ છે.")
                            }.onFailure {
                                onShowMessage("PDF બનાવવામાં ભૂલ આવી.")
                            }
                        },
                        onSaveToDiary = {
                            onSaveReplyToDiary(stripRawMarkdownForCopy(msg.text))
                        },
                        onOpenSettings = onOpenSettings
                    )
                }

                if (isSending) {
                    item(key = "navin_ai_typing") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            NavinAiLogo(
                                size = 26.dp,
                                primaryColor = HeaderDeepGreen,
                                accentColor = HeaderRoyalGold,
                                contentDescription = "Navin AI વિચાર કરી રહ્યું છે"
                            )
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp),
                                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = HeaderDeepGreen
                                    )
                                    Text(
                                        text = "Navin AI વિશ્લેષણ કરી રહ્યું છે...",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 12.5.sp,
                                        color = HeaderDeepGreen
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Docked Single-Line Quick Prompt Chips + Rounded Pill Bottom Input Bar
        com.example.ui.sarthi.NavinAiDockedPromptChips(
            isEnabled = !isSending,
            onChipClick = { prompt ->
                if (!isSending) {
                    onSendMessage(prompt, "", null, null, "")
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(canvasBg)
                .then(if (showEmbeddedHeader) Modifier.imePadding() else Modifier)
                .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (attachedPhotoPath.isNotBlank() || !attachedPdfBase64.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (attachedPhotoPath.isNotBlank()) {
                        PhotoPreviewThumb(
                            photoPath = attachedPhotoPath,
                            contentDescription = "જોડેલો ફોટો",
                            modifier = Modifier.size(44.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(HeaderDeepGreen),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PictureAsPdf,
                                contentDescription = "જોડેલું ડોક્યુમેન્ટ",
                                tint = HeroPillGoldBg,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (attachedPhotoPath.isNotBlank()) "ફોટો તૈયાર છે" else attachedPdfName.ifBlank { "ડોક્યુમેન્ટ તૈયાર છે" },
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HeaderDeepGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "પ્રશ્ન લખો અથવા સીધું Send દબાવો",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            color = NavinAiMutedText
                        )
                    }
                    IconButton(
                        onClick = {
                            attachedPhotoPath = ""
                            attachedBitmap = null
                            attachedPdfBase64 = null
                            attachedPdfName = ""
                        }
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "હટાવો", tint = HeaderDeepGreen)
                    }
                }
            }

            // Rounded Pill Composer Container
            Surface(
                shape = RoundedCornerShape(30.dp),
                color = Color.White,
                border = BorderStroke(1.dp, NavinAiChipBorderColor),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left '+' Attach Menu
                    Box {
                        IconButton(
                            onClick = { showAttachMenu = true },
                            enabled = !isSending,
                            modifier = Modifier.testTag("navin_ai_attach_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "ફોટો / PDF / વિડિઓ / ડોક્યુમેન્ટ જોડો",
                                tint = HeaderDeepGreen,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showAttachMenu,
                            onDismissRequest = { showAttachMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("કેમેરાથી ફોટો પાડો", fontFamily = GujaratiFontFamily) },
                                leadingIcon = { Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = HeaderDeepGreen) },
                                onClick = {
                                    showAttachMenu = false
                                    runCatching {
                                        val (file, uri) = PhotoWatermarkHelper.createCameraCaptureFile(context)
                                        pendingCameraFile = file
                                        cameraLauncher.launch(uri)
                                    }.onFailure {
                                        onShowMessage("કેમેરા ખોલવામાં ભૂલ આવી.")
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("ગેલેરીમાંથી ફોટો પસંદ કરો", fontFamily = GujaratiFontFamily) },
                                leadingIcon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = HeaderDeepGreen) },
                                onClick = {
                                    showAttachMenu = false
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("PDF / ડોક્યુમેન્ટ જોડો", fontFamily = GujaratiFontFamily) },
                                leadingIcon = { Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = HeaderDeepGreen) },
                                onClick = {
                                    showAttachMenu = false
                                    pdfLauncher.launch(arrayOf("application/pdf", "text/plain"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("વિડિઓ પસંદ કરો", fontFamily = GujaratiFontFamily) },
                                leadingIcon = { Icon(Icons.Filled.Videocam, contentDescription = null, tint = HeaderDeepGreen) },
                                onClick = {
                                    showAttachMenu = false
                                    videoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                }
                            )
                        }
                    }

                    // Center Text Input
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 10.dp, horizontal = 2.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = "ગુજરાતી, હિન્દી કે અંગ્રેજીમાં પૂછો...",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 13.5.sp,
                                color = Color(0xFF94A3B8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            textStyle = TextStyle(
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 14.sp,
                                color = HeaderDeepGreen,
                                lineHeight = 20.sp
                            ),
                            cursorBrush = SolidColor(HeaderDeepGreen),
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitCurrentMessage() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("navin_ai_input_field")
                        )
                    }

                    // Globe Web Search Icon
                    if (onGlobeClick != null) {
                        IconButton(
                            onClick = onGlobeClick,
                            enabled = !isSending,
                            modifier = Modifier.testTag("navin_ai_globe_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = "વેબ સર્ચ",
                                tint = Color(0xFF64748B),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    // Golden Voice Mic Button
                    IconButton(
                        onClick = { launchGujaratiVoice() },
                        enabled = !isSending,
                        modifier = Modifier.testTag("navin_ai_voice_btn")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFC8A03B).copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = "ગુજરાતીમાં બોલીને પૂછો",
                                tint = Color(0xFFB0892B),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Round Light Forest Green Send Button (#3E7A5D, disabled #C6D2CC)
                    val canSend = !isSending && (inputText.isNotBlank() || attachedBitmap != null || !attachedPdfBase64.isNullOrBlank())
                    FilledIconButton(
                        onClick = { submitCurrentMessage() },
                        enabled = canSend,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = NavinAiStarForestGreen,
                            contentColor = Color.White,
                            disabledContainerColor = NavinAiSendDisabledColor,
                            disabledContentColor = Color.White
                        ),
                        modifier = Modifier.testTag("navin_ai_send_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "મોકલો",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    // Offline Chat History Modal Sheet
    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            containerColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        NavinAiLogo(
                            size = 24.dp,
                            primaryColor = HeaderDeepGreen,
                            accentColor = HeaderRoyalGold,
                            contentDescription = null
                        )
                        Text(
                            text = "Navin AI ચેટ હિસ્ટ્રી",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen
                        )
                    }
                    TextButton(
                        onClick = {
                            showHistorySheet = false
                            startNewChat()
                        }
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("નવી ચેટ", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (savedSessions.isEmpty()) {
                    Text(
                        text = "હજુ કોઈ જૂની ચેટ સેવ થયેલ નથી.",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 13.5.sp,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(savedSessions, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = NavinAiCanvasBg,
                                border = BorderStroke(1.dp, NavinAiChipBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        activeSessionId = item.id
                                        onRestoreMessages(item.messages)
                                        showHistorySheet = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    NavinAiLogo(
                                        size = 24.dp,
                                        primaryColor = HeaderDeepGreen,
                                        accentColor = HeaderRoyalGold,
                                        contentDescription = null
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = HeaderDeepGreen,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.updatedAtLabel} • ${item.messages.size} સંદેશ",
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 11.sp,
                                            color = Color(0xFF64748B),
                                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                savedSessions = withContext(Dispatchers.IO) {
                                                    NavinAiChatHistoryStore.deleteSession(context, item.id)
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "હિસ્ટ્રી કાઢો",
                                            tint = HeaderSosRed,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ModeTogglePill(
    label: String,
    selected: Boolean,
    icon: @Composable (Boolean) -> Unit,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) HeaderDeepGreen else Color.White,
        border = if (selected) null else BorderStroke(1.dp, NavinAiChipBorder),
        shadowElevation = if (selected) 2.dp else 0.5.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon(selected)
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) Color.White else HeaderDeepGreen,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class SmartAgentCardSpec(
    val title: String,
    val subtitle: String,
    val accentColor: Color,
    val prompt: String
)

private val SMART_AGENT_CARDS = listOf(
    SmartAgentCardSpec(
        title = "વન કાયદા નિષ્ણાત",
        subtitle = "WPA 1972 • IFA 1927 • POR",
        accentColor = NavinAiStarForestGreen,
        prompt = "તમે ગુજરાત વન કાયદા નિષ્ણાત છો. WPA 1972, IFA 1927 અને POR પ્રક્રિયા અંગે મારે સચોટ કાયદાકીય માર્ગદર્શન જોઈએ છે."
    ),
    SmartAgentCardSpec(
        title = "સત્તાવાર રિપોર્ટ લેખક",
        subtitle = "પંચનામું • પત્ર • દૈનિક નોંધ",
        accentColor = NavinAiStarRoyalGold,
        prompt = "તમે સત્તાવાર વન વિભાગ રિપોર્ટ લેખક છો. આજની કામગીરી માટે સત્તાવાર રિપોર્ટનો ફોર્મેટ તૈયાર કરી આપો."
    ),
    SmartAgentCardSpec(
        title = "GIS & ફિલ્ડ સહાયક",
        subtitle = "નકશો • GPS • બીટ પેટ્રોલિંગ",
        accentColor = NavinAiStarRoyalGold,
        prompt = "તમે GIS અને ફિલ્ડ સહાયક છો. બીટ પેટ્રોલિંગ, GPS કોઓર્ડિનેટ્સ અને બાઉન્ડ્રી ચકાસણી માટે મદદ કરો."
    ),
    SmartAgentCardSpec(
        title = "વન્યજીવ & જૈવવિવિધતા",
        subtitle = "પ્રજાતિ • રેસ્ક્યૂ • સંરક્ષણ",
        accentColor = NavinAiStarForestGreen,
        prompt = "તમે વન્યજીવ અને જૈવવિવિધતા નિષ્ણાત છો. વન્યજીવ રેસ્ક્યૂ પ્રોટોકોલ અને પ્રજાતિ ઓળખમાં માર્ગદર્શન આપો."
    )
)

@Composable
private fun NavinAiCenteredWelcome(
    @Suppress("UNUSED_PARAMETER") officerName: String,
    isEnabled: Boolean = true,
    onAgentPromptClick: (String) -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 380.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        NavinAiLogo(
            size = 58.dp,
            primaryColor = NavinAiStarForestGreen,
            contentDescription = "Navin AI"
        )

        Spacer(Modifier.height(2.dp))

        Text(
            text = "નમસ્તે! હું Navin AI છું",
            fontFamily = NotoSansGujaratiFontFamily,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = NavinAiHeadingGreen,
            textAlign = TextAlign.Center,
            lineHeight = 30.sp
        )

        Text(
            text = "તમારો ડિજિટલ સહાયક, તો તમારી શું મદદ કરી શકું?",
            fontFamily = NotoSansGujaratiFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = NavinAiStarRoyalGold,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp
        )

        Spacer(Modifier.height(6.dp))

        // Compact 2×2 Smart Agent Grid with alternating #3E7A5D & #B58D31 left accent borders (3.5.dp)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SmartAgentGridCard(SMART_AGENT_CARDS[0], isEnabled, onAgentPromptClick, Modifier.weight(1f))
                SmartAgentGridCard(SMART_AGENT_CARDS[1], isEnabled, onAgentPromptClick, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SmartAgentGridCard(SMART_AGENT_CARDS[2], isEnabled, onAgentPromptClick, Modifier.weight(1f))
                SmartAgentGridCard(SMART_AGENT_CARDS[3], isEnabled, onAgentPromptClick, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SmartAgentGridCard(
    spec: SmartAgentCardSpec,
    isEnabled: Boolean,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, NavinAiChipBorderColor),
        shadowElevation = 1.dp,
        modifier = modifier
            .heightIn(min = 76.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = isEnabled) { onClick(spec.prompt) }
            .testTag("smart_agent_card_${spec.title.hashCode()}")
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .fillMaxHeight()
                    .background(spec.accentColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 11.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = spec.title,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.8.sp,
                    lineHeight = 17.sp,
                    color = NavinAiHeadingGreen,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = spec.subtitle,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 10.5.sp,
                    color = NavinAiStarRoyalGold,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun isApiKeyRelatedError(text: String): Boolean {
    return text.contains("API Key", ignoreCase = true) ||
        text.contains("HTTP 401", ignoreCase = true) ||
        text.contains("HTTP 403", ignoreCase = true) ||
        text.contains("સેટ કરેલ નથી", ignoreCase = true)
}

@Composable
private fun NavinAiMessageBubble(
    message: NavinAiMessage,
    onCopy: () -> Unit,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onDownloadPdf: () -> Unit,
    onSaveToDiary: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val isUser = message.isUser
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isUser) {
            if (message.isError) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = "ભૂલ",
                    tint = HeaderSosRed,
                    modifier = Modifier
                        .padding(top = 4.dp, end = 8.dp)
                        .size(24.dp)
                )
            } else {
                // Official Forest Green star avatar for every Navin AI reply
                NavinAiLogo(
                    size = 28.dp,
                    primaryColor = NavinAiStarForestGreen,
                    accentColor = NavinAiStarRoyalGold,
                    contentDescription = "Navin AI",
                    modifier = Modifier.padding(top = 4.dp, end = 8.dp)
                )
            }
        }

        Column(
            modifier = if (isUser) Modifier.widthIn(max = 310.dp) else Modifier.weight(1f),
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
        ) {
            Surface(
                color = when {
                    message.isError -> SosEmergencyContainer
                    isUser -> NavinAiStarForestGreen
                    else -> Color.White
                },
                shape = if (isUser) {
                    RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp)
                } else {
                    RoundedCornerShape(6.dp, 16.dp, 16.dp, 16.dp)
                },
                border = when {
                    !isUser && !message.isError -> BorderStroke(1.dp, NavinAiChipBorder)
                    isUser -> null
                    else -> null
                },
                shadowElevation = if (isUser) 1.dp else 1.dp,
                modifier = if (!isUser) Modifier.fillMaxWidth() else Modifier
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (message.photoPath.isNotBlank()) {
                        PhotoPreviewThumb(
                            photoPath = message.photoPath,
                            contentDescription = "મોકલેલો ફોટો",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    if (message.text.isNotBlank()) {
                        if (!isUser && !message.isError) {
                            NavinAiNotionContent(rawText = message.text)
                        } else {
                            Text(
                                text = if (message.isError) stripRawMarkdownForCopy(message.text) else message.text,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 13.5.sp,
                                color = if (message.isError) Color(0xFF690005) else Color.White
                            )
                        }
                    }
                }
            }

            if (!isUser && message.isError && isApiKeyRelatedError(message.text)) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onOpenSettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HeaderDeepGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("navin_ai_open_settings_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = null,
                        tint = HeroPillGoldBg,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "સેટિંગ્સમાં API Key સેટ કરો",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // One-tap Legal Action Row below every AI reply
            if (!isUser && !message.isError && message.text.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReplyActionChip(Icons.Filled.ContentCopy, "નકલ (Copy)", onCopy)
                    ReplyActionChip(Icons.Filled.Share, "WhatsApp શેર", onWhatsApp)
                    ReplyActionChip(Icons.Filled.BookmarkAdd, "ડાયરીમાં સેવ", onSaveToDiary)
                    ReplyActionChip(Icons.Filled.PictureAsPdf, "A4 PDF પ્રિન્ટ/ડાઉનલોડ", onDownloadPdf)
                    ReplyActionChip(Icons.Filled.Call, "કૉલ કરો", onCall)
                }
            }

            Text(
                text = message.timestamp,
                fontFamily = HeaderEnglishSansFamily,
                fontSize = 10.5.sp,
                color = Color(0xFF64748B),
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp)
            )
        }
    }
}

@Composable
private fun ReplyActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = Color.White,
            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = HeaderDeepGreen,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HeaderDeepGreen,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

private fun extractPhoneNumber(text: String): String {
    val regex = Regex("""(?:\+91[\s-]?)?[6-9]\d{9}""")
    return regex.find(text)?.value?.replace(Regex("""[\s-]"""), "").orEmpty()
}

private fun queryFileDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
