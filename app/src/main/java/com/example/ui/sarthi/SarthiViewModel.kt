package com.example.ui.sarthi

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.UserSessionPreferences
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class SarthiUiState(
    val activeSessionId: String = UUID.randomUUID().toString(),
    val activeSessionTitle: String = "નવી વાતચીત",
    val activeCategoryId: String = "",
    val activeCategoryTitle: String = "",
    val activeCategorySpecialization: String = "",
    val messages: List<SarthiMessage> = emptyList(),
    val sessions: List<SarthiChatSession> = emptyList(),
    val settings: SarthiSettings = SarthiSettings(),
    val webSearchEnabled: Boolean = false,
    val pendingAttachment: SarthiAttachment? = null,
    val isLoadingAttachment: Boolean = false,
    val isGenerating: Boolean = false,
    val providerStates: List<SarthiProviderState> = defaultInitialProviderStates(),
    val statusNotice: String? = null
)

private fun defaultInitialProviderStates(): List<SarthiProviderState> = listOf(
    SarthiProviderState(
        SarthiProvider.AUTO,
        SarthiProviderStatus.CONFIGURED,
        "Google Gemini • Connected (સક્રિય)"
    ),
    SarthiProviderState(
        SarthiProvider.GEMINI,
        SarthiProviderStatus.CONFIGURED,
        "Google Gemini • Connected (સક્રિય)"
    )
)

class SarthiViewModel(
    private val app: Application,
    private val repository: SarthiRepository,
    private val modelRouter: SarthiModelRouter
) : ViewModel() {

    private val _uiState = MutableStateFlow(SarthiUiState())
    val uiState: StateFlow<SarthiUiState> = _uiState.asStateFlow()

    private var streamJob: Job? = null
    private var lastSubmittedPrompt: String = ""
    private var lastSubmittedAttachment: SarthiAttachment? = null

    init {
        val localSettings = repository.loadLocalSettings()
        val localSessions = repository.loadLocalSessions()
        _uiState.update {
            it.copy(
                settings = localSettings,
                webSearchEnabled = localSettings.webSearchDefault,
                sessions = localSessions
            )
        }
        refreshProviderStatuses()
        syncFromCloudSilently()
    }

    private fun syncFromCloudSilently() {
        viewModelScope.launch {
            repository.fetchRemoteSettings()?.let { remoteSettings ->
                _uiState.update {
                    it.copy(
                        settings = remoteSettings,
                        webSearchEnabled = remoteSettings.webSearchDefault
                    )
                }
            }
            repository.fetchRemoteSessions()?.let { remoteSessions ->
                _uiState.update { it.copy(sessions = remoteSessions) }
            }
        }
    }

    fun refreshProviderStatuses() {
        viewModelScope.launch {
            val states = modelRouter.inspectProviderStates()
            _uiState.update { it.copy(providerStates = states) }
        }
    }

    fun clearStatusNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    fun toggleWebSearch() {
        _uiState.update { it.copy(webSearchEnabled = !it.webSearchEnabled) }
    }

    fun toggleDarkMode() {
        val next = _uiState.value.settings.copy(darkMode = !_uiState.value.settings.darkMode)
        _uiState.update { it.copy(settings = next) }
        viewModelScope.launch { repository.saveSettings(next) }
    }

    fun setLanguage(language: SarthiLanguage) {
        val next = _uiState.value.settings.copy(language = language)
        _uiState.update { it.copy(settings = next) }
        viewModelScope.launch { repository.saveSettings(next) }
    }

    fun attachCurrentGpsLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingAttachment = true) }
            val coord = com.example.util.LocationHelper.getCurrentLocation(app)
            if (coord == null || (coord.latitude == 0.0 && coord.longitude == 0.0)) {
                _uiState.update {
                    it.copy(
                        isLoadingAttachment = false,
                        statusNotice = "GPS લોકેશન મળી શક્યું નથી. કૃપા કરીને GPS/લોકેશન ચાલુ કરો."
                    )
                }
            } else {
                val formatted = coord.formatText()
                val accText = if (coord.accuracyMeters > 0f) " (±${coord.accuracyMeters.toInt()}m)" else ""
                val altText = if (coord.altitudeMeters != 0.0) ", ઊંચાઈ: ${coord.altitudeMeters.toInt()}m" else ""
                val att = SarthiAttachment(
                    displayName = formatted,
                    mimeType = "text/plain",
                    kind = SarthiAttachmentKind.LOCATION,
                    extractedText = "અક્ષાંશ/રેખાંશ (WGS84): $formatted$accText$altText\nGoogle Maps લિંક: https://maps.google.com/?q=${coord.latitude},${coord.longitude}"
                )
                _uiState.update {
                    it.copy(
                        pendingAttachment = att,
                        isLoadingAttachment = false,
                        statusNotice = "GPS લોકેશન જોડવામાં આવ્યું: $formatted"
                    )
                }
            }
        }
    }

    fun updateSettings(newSettings: SarthiSettings) {
        _uiState.update {
            it.copy(
                settings = newSettings,
                webSearchEnabled = newSettings.webSearchDefault
            )
        }
        viewModelScope.launch {
            repository.saveSettings(newSettings)
            refreshProviderStatuses()
        }
    }

    fun attachUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingAttachment = true) }
            val result = SarthiAttachmentHelper.loadFromUri(app, uri)
            result.onSuccess { attachment ->
                _uiState.update {
                    it.copy(
                        pendingAttachment = attachment,
                        isLoadingAttachment = false,
                        statusNotice = "${attachment.displayName} જોડવામાં આવી."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingAttachment = false,
                        statusNotice = err.localizedMessage ?: "ફાઈલ જોડવામાં ભૂલ આવી."
                    )
                }
            }
        }
    }

    fun clearPendingAttachment() {
        _uiState.update { it.copy(pendingAttachment = null) }
    }

    fun startNewChat() {
        cancelGeneration()
        lastSubmittedPrompt = ""
        lastSubmittedAttachment = null
        _uiState.update {
            it.copy(
                activeSessionId = UUID.randomUUID().toString(),
                activeSessionTitle = "નવી વાતચીત",
                activeCategoryId = "",
                activeCategoryTitle = "",
                activeCategorySpecialization = "",
                messages = emptyList(),
                pendingAttachment = null,
                isGenerating = false
            )
        }
    }

    fun openQuickCard(card: SarthiQuickCard, fieldSummaryHint: String = "") {
        _uiState.update {
            it.copy(
                activeCategoryId = card.id,
                activeCategoryTitle = card.title,
                activeCategorySpecialization = card.systemSpecialization
            )
        }
        sendMessage(
            rawText = card.starterPrompt,
            fieldSummaryHint = fieldSummaryHint
        )
    }

    fun openQuickPrompt(promptRow: SarthiQuickPromptRow, fieldSummaryHint: String = "") {
        val matchedCard = SARTHI_QUICK_CARDS.firstOrNull { it.id == promptRow.categoryId }
        _uiState.update {
            it.copy(
                activeCategoryId = matchedCard?.id.orEmpty(),
                activeCategoryTitle = matchedCard?.title.orEmpty(),
                activeCategorySpecialization = matchedCard?.systemSpecialization.orEmpty()
            )
        }
        sendMessage(
            rawText = promptRow.promptText,
            fieldSummaryHint = fieldSummaryHint
        )
    }

    fun resumeSession(session: SarthiChatSession) {
        cancelGeneration()
        val matchedCard = SARTHI_QUICK_CARDS.firstOrNull { it.id == session.categoryId }
        _uiState.update {
            it.copy(
                activeSessionId = session.id,
                activeSessionTitle = session.title,
                activeCategoryId = session.categoryId,
                activeCategoryTitle = matchedCard?.title.orEmpty(),
                activeCategorySpecialization = matchedCard?.systemSpecialization.orEmpty(),
                messages = session.messages,
                pendingAttachment = null,
                isGenerating = false
            )
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            val remaining = repository.deleteSession(sessionId)
            _uiState.update { state ->
                if (state.activeSessionId == sessionId) {
                    state.copy(
                        sessions = remaining,
                        activeSessionId = UUID.randomUUID().toString(),
                        activeSessionTitle = "નવી વાતચીત",
                        activeCategoryId = "",
                        activeCategoryTitle = "",
                        activeCategorySpecialization = "",
                        messages = emptyList()
                    )
                } else {
                    state.copy(sessions = remaining)
                }
            }
        }
    }

    fun cancelGeneration() {
        streamJob?.cancel()
        streamJob = null
        _uiState.update { state ->
            val settled = state.messages.map { m ->
                if (m.isStreaming) m.copy(isStreaming = false) else m
            }
            state.copy(messages = settled, isGenerating = false)
        }
    }

    fun regenerateLastReply(fieldSummaryHint: String = "") {
        val current = _uiState.value
        if (current.isGenerating) return
        val lastUserIdx = current.messages.indexOfLast { it.isUser }
        if (lastUserIdx < 0) return

        val lastUserMsg = current.messages[lastUserIdx]
        val historyBefore = current.messages.take(lastUserIdx)
        val trimmedList = current.messages.take(lastUserIdx + 1)
        val promptToRetry = lastUserMsg.text.ifBlank { lastSubmittedPrompt }
        val attachmentToRetry = if (promptToRetry == lastSubmittedPrompt) lastSubmittedAttachment else null

        executeStream(
            baseMessages = trimmedList,
            historyForModel = historyBefore,
            promptText = promptToRetry,
            attachment = attachmentToRetry,
            fieldSummaryHint = fieldSummaryHint
        )
    }

    fun sendMessage(
        rawText: String,
        fieldSummaryHint: String = ""
    ) {
        val state = _uiState.value
        if (state.isGenerating) return
        val trimmed = rawText.trim()
        val attachment = state.pendingAttachment
        if (trimmed.isBlank() && attachment == null) return

        lastSubmittedPrompt = trimmed
        lastSubmittedAttachment = attachment

        val attSummary = attachment?.let {
            val sz = SarthiAttachmentHelper.formatSize(it.sizeBytes)
            "${it.kind.labelGu}: ${it.displayName}${if (sz.isNotBlank()) " ($sz)" else ""}"
        }.orEmpty()

        val userMsg = SarthiMessage(
            isUser = true,
            text = trimmed.ifBlank { "જોડેલી ફાઈલ (${attachment?.displayName.orEmpty()}) નું વિશ્લેષણ કરો." },
            attachmentSummary = attSummary,
            webSearchUsed = state.webSearchEnabled
        )

        val newTitle = if (state.messages.isEmpty()) {
            (trimmed.ifBlank { attachment?.displayName.orEmpty() })
                .replace('\n', ' ')
                .take(44)
                .ifBlank { "Navin AI વાતચીત" }
        } else {
            state.activeSessionTitle
        }

        _uiState.update {
            it.copy(
                activeSessionTitle = newTitle,
                pendingAttachment = null
            )
        }

        executeStream(
            baseMessages = state.messages + userMsg,
            historyForModel = state.messages,
            promptText = trimmed,
            attachment = attachment,
            fieldSummaryHint = fieldSummaryHint
        )
    }

    private fun executeStream(
        baseMessages: List<SarthiMessage>,
        historyForModel: List<SarthiMessage>,
        promptText: String,
        attachment: SarthiAttachment?,
        fieldSummaryHint: String
    ) {
        val state = _uiState.value
        val placeholderId = UUID.randomUUID().toString()
        val placeholder = SarthiMessage(
            id = placeholderId,
            isUser = false,
            text = "",
            modelLabel = state.settings.selectedProvider.displayName,
            isStreaming = true
        )

        _uiState.update {
            it.copy(
                messages = baseMessages + placeholder,
                isGenerating = true
            )
        }

        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            modelRouter.streamReply(
                provider = state.settings.selectedProvider,
                language = state.settings.language,
                history = historyForModel,
                userPrompt = promptText,
                attachment = attachment,
                webSearchEnabled = state.webSearchEnabled,
                categorySpecialization = state.activeCategorySpecialization,
                fieldSummaryHint = fieldSummaryHint
            ).collect { event ->
                when (event) {
                    is SarthiStreamEvent.Delta -> {
                        _uiState.update { cur ->
                            cur.copy(
                                messages = cur.messages.map { m ->
                                    if (m.id == placeholderId) {
                                        m.copy(
                                            text = event.partialText,
                                            modelLabel = event.modelLabel,
                                            sources = event.sources,
                                            webSearchUsed = event.webSearchUsed,
                                            isStreaming = true,
                                            isError = false
                                        )
                                    } else m
                                }
                            )
                        }
                    }

                    is SarthiStreamEvent.Completed -> {
                        var finishedSession: SarthiChatSession? = null
                        _uiState.update { cur ->
                            val updatedMsgs = cur.messages.map { m ->
                                if (m.id == placeholderId) {
                                    m.copy(
                                        text = event.fullText,
                                        modelLabel = event.modelLabel,
                                        sources = event.sources,
                                        webSearchUsed = event.webSearchUsed,
                                        isStreaming = false,
                                        isError = false
                                    )
                                } else m
                            }
                            finishedSession = SarthiChatSession(
                                id = cur.activeSessionId,
                                title = cur.activeSessionTitle,
                                categoryId = cur.activeCategoryId,
                                messages = updatedMsgs
                            )
                            cur.copy(
                                messages = updatedMsgs,
                                isGenerating = false
                            )
                        }
                        finishedSession?.let { sess ->
                            val updatedList = repository.saveSession(sess)
                            _uiState.update { it.copy(sessions = updatedList) }
                        }
                    }

                    is SarthiStreamEvent.Error -> {
                        var finishedSession: SarthiChatSession? = null
                        _uiState.update { cur ->
                            val updatedMsgs = cur.messages.map { m ->
                                if (m.id == placeholderId) {
                                    m.copy(
                                        text = event.messageGu,
                                        modelLabel = cur.settings.selectedProvider.displayName,
                                        isStreaming = false,
                                        isError = true
                                    )
                                } else m
                            }
                            finishedSession = SarthiChatSession(
                                id = cur.activeSessionId,
                                title = cur.activeSessionTitle,
                                categoryId = cur.activeCategoryId,
                                messages = updatedMsgs
                            )
                            cur.copy(
                                messages = updatedMsgs,
                                isGenerating = false
                            )
                        }
                        if (!event.isUnconfigured) {
                            finishedSession?.let { sess ->
                                val updatedList = repository.saveSession(sess)
                                _uiState.update { it.copy(sessions = updatedList) }
                            }
                        }
                    }
                }
            }
        }
    }

    class Factory(
        private val app: Application,
        private val userId: String,
        private val isLocalMode: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val prefs = UserSessionPreferences(app)
            val repo = SarthiRepository(app, userId, isLocalMode)
            val router = SarthiModelRouter(app, prefs)
            return SarthiViewModel(app, repo, router) as T
        }
    }
}
