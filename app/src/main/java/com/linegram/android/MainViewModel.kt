package com.linegram.android

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.linegram.android.core.ayu.AyuSettings
import com.linegram.android.core.ayu.ThemeMode
import com.linegram.android.core.config.PerfSettings
import com.linegram.android.core.config.TelegramCredentials
import com.linegram.android.data.model.ChatFolderTab
import com.linegram.android.data.model.ChatListItem
import com.linegram.android.data.model.EditRevision
import com.linegram.android.data.model.MessageItem
import com.linegram.android.data.model.PerformanceStats
import com.linegram.android.nativeaccel.NativeAccel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as LineGramApp).container
    val mediaPipeline = container.mediaPipeline

    val credentials: StateFlow<TelegramCredentials> = container.credentialsStore.credentials
    val perfSettings: StateFlow<PerfSettings> = container.credentialsStore.perfSettings
    val ayuSettings: StateFlow<AyuSettings> = container.ayuSettingsStore.settings
    val historyStats: StateFlow<Pair<Int, Int>> = container.repository.historyStats
    val authState: StateFlow<TdApi.AuthorizationState?> = container.tdEngine.authState
    val connectionState: StateFlow<TdApi.ConnectionState?> = container.tdEngine.connectionState
    val chats: StateFlow<List<ChatListItem>> = container.repository.chatsFlow
    val searchResults: StateFlow<List<ChatListItem>?> = container.repository.searchResults
    val folders: StateFlow<List<ChatFolderTab>> = container.repository.foldersFlow
    val activeFolder: StateFlow<ChatFolderTab> = container.repository.activeFolder
    val activeMessages: StateFlow<List<MessageItem>> = container.repository.activeChatMessages
    val activeChatSubtitle: StateFlow<String> = container.repository.activeChatSubtitle
    val activeChatTyping: StateFlow<String?> = container.repository.activeChatTyping
    val fileUpdateTick: StateFlow<Long> = container.repository.fileUpdateTick
    val userLabel: StateFlow<String?> = container.repository.currentUserLabel

    private val _forceApiConfig = MutableStateFlow(false)
    val forceApiConfig: StateFlow<Boolean> = _forceApiConfig.asStateFlow()

    private val _selectedChat = MutableStateFlow<ChatListItem?>(null)
    val selectedChat: StateFlow<ChatListItem?> = _selectedChat.asStateFlow()

    private val _showPerformance = MutableStateFlow(false)
    val showPerformance: StateFlow<Boolean> = _showPerformance.asStateFlow()

    private val _showAyuSettings = MutableStateFlow(false)
    val showAyuSettings: StateFlow<Boolean> = _showAyuSettings.asStateFlow()

    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()

    private val _uiError = MutableStateFlow<String?>(null)
    val uiError: StateFlow<String?> = _uiError.asStateFlow()

    private var searchJob: Job? = null

    init {
        val currentCreds = credentials.value
        if (currentCreds.isValid) {
            container.tdEngine.start(currentCreds.apiId, currentCreds.apiHash)
        }
        viewModelScope.launch {
            container.tdEngine.authState.collect { state ->
                if (state is TdApi.AuthorizationStateReady) {
                    container.repository.loadMe()
                    container.repository.loadMoreChats(limit = 60)
                }
            }
        }
        viewModelScope.launch {
            container.tdEngine.engineError.collect { err ->
                if (!err.isNullOrBlank()) _uiError.value = err
            }
        }
        viewModelScope.launch {
            container.ayuSettingsStore.settings.collect { settings ->
                container.tdEngine.setOnlineOption(!settings.effectiveDontSendOnline)
            }
        }
    }

    fun saveApiCredentials(apiId: Int, apiHash: String) {
        container.credentialsStore.saveCredentials(apiId, apiHash)
        _forceApiConfig.value = false
        _uiError.value = null
        container.tdEngine.restartWithCredentials(apiId, apiHash)
    }

    fun openApiConfig() {
        _showPerformance.value = false
        _showAyuSettings.value = false
        _forceApiConfig.value = true
    }

    fun submitPhone(phone: String) {
        viewModelScope.launch {
            _authBusy.value = true
            _uiError.value = null
            runCatching { container.tdEngine.send(TdApi.SetAuthenticationPhoneNumber(phone, null)) }
                .onFailure { _uiError.value = it.message }
            _authBusy.value = false
        }
    }

    fun submitCode(code: String) {
        viewModelScope.launch {
            _authBusy.value = true
            _uiError.value = null
            runCatching { container.tdEngine.send(TdApi.CheckAuthenticationCode(code)) }
                .onFailure { _uiError.value = it.message }
            _authBusy.value = false
        }
    }

    fun submitPassword(password: String) {
        viewModelScope.launch {
            _authBusy.value = true
            _uiError.value = null
            runCatching { container.tdEngine.send(TdApi.CheckAuthenticationPassword(password)) }
                .onFailure { _uiError.value = it.message }
            _authBusy.value = false
        }
    }

    fun selectFolder(tab: ChatFolderTab) {
        viewModelScope.launch { container.repository.selectFolder(tab) }
    }

    fun onSearchQueryChanged(query: String) {
        searchJob?.cancel()
        if (query.isBlank()) {
            container.repository.clearSearch()
            return
        }
        searchJob = viewModelScope.launch {
            delay(180)
            container.repository.searchChats(query)
        }
    }

    fun loadMoreChats() {
        viewModelScope.launch { container.repository.loadMoreChats(limit = 50) }
    }

    fun openChat(item: ChatListItem) {
        _selectedChat.value = item
        viewModelScope.launch { container.repository.openChat(item.id) }
    }

    fun openSavedMessages() {
        viewModelScope.launch {
            container.repository.openSavedMessages()?.let { openChat(it) }
        }
    }

    fun closeChat() {
        val current = _selectedChat.value ?: return
        _selectedChat.value = null
        viewModelScope.launch { container.repository.closeChat(current.id) }
    }

    fun loadOlderMessages(fromMessageId: Long) {
        val chatId = _selectedChat.value?.id ?: return
        viewModelScope.launch { container.repository.loadChatHistory(chatId, fromMessageId, limit = 40) }
    }

    fun sendMessage(text: String, replyToMessageId: Long) {
        val chatId = _selectedChat.value?.id ?: return
        viewModelScope.launch { container.repository.sendTextMessage(chatId, text, replyToMessageId) }
    }

    fun editMessage(messageId: Long, newText: String) {
        val chatId = _selectedChat.value?.id ?: return
        viewModelScope.launch { container.repository.editTextMessage(chatId, messageId, newText) }
    }

    fun toggleReaction(messageId: Long, emoji: String, chosen: Boolean) {
        val chatId = _selectedChat.value?.id ?: return
        viewModelScope.launch { container.repository.toggleReaction(chatId, messageId, emoji, chosen) }
    }

    fun sendTyping() {
        val chatId = _selectedChat.value?.id ?: return
        viewModelScope.launch { container.repository.sendTyping(chatId) }
    }

    fun deleteMessage(messageId: Long) {
        val chatId = _selectedChat.value?.id ?: return
        viewModelScope.launch { container.repository.deleteMessage(chatId, messageId, revoke = true) }
    }

    fun forceMarkChatRead() {
        val chatId = _selectedChat.value?.id ?: return
        viewModelScope.launch { container.repository.forceMarkChatRead(chatId) }
    }

    suspend fun loadEditHistory(messageId: Long): List<EditRevision> {
        val chatId = _selectedChat.value?.id ?: return emptyList()
        return container.repository.getEditHistory(chatId, messageId)
    }

    fun updateAyuSettings(transform: (AyuSettings) -> AyuSettings) {
        container.ayuSettingsStore.update(transform)
    }

    fun toggleGhostMode(enabled: Boolean) {
        container.ayuSettingsStore.update { it.copy(ghostModeEnabled = enabled) }
    }

    fun cycleTheme() {
        val modes = ThemeMode.entries
        container.ayuSettingsStore.update { s ->
            val nextIdx = (modes.indexOf(s.themeMode) + 1) % modes.size
            s.copy(themeMode = modes[nextIdx])
        }
    }

    fun clearAyuHistory() {
        viewModelScope.launch { container.repository.clearAyuHistory() }
    }

    fun openAyuSettings() {
        _showPerformance.value = false
        _showAyuSettings.value = true
    }

    fun closeAyuSettings() {
        _showAyuSettings.value = false
    }

    fun openPerformance() {
        _showAyuSettings.value = false
        _showPerformance.value = true
    }

    fun closePerformance() {
        _showPerformance.value = false
    }

    fun performanceStats(): PerformanceStats = PerformanceStats(
        abiInfo = NativeAccel.runtimeInfo(),
        is32BitOnly = container.credentialsStore.is32BitOnlyDevice,
        cacheUsageKb = container.bitmapCache.currentSizeKb,
        cacheMaxKb = container.bitmapCache.maxSizeKb,
        cacheHitRate = container.bitmapCache.hitRatePercent,
        loadedLazyModules = container.lazyModules.loadedModuleNames(),
        activeDownloads = container.mediaPipeline.activeDownloadsCount,
        lowRamMode = container.credentialsStore.perfSettings.value.lowRamRgb565Mode
    )

    fun setLowRamMode(enabled: Boolean) = container.credentialsStore.setLowRamRgb565Mode(enabled)
    fun setPauseOffscreenAnimations(enabled: Boolean) = container.credentialsStore.setPauseOffscreenAnimations(enabled)
    fun setAutoDownloadThumbnails(enabled: Boolean) = container.credentialsStore.setAutoDownloadThumbnails(enabled)
    fun clearRamCache() = container.bitmapCache.clear()

    fun logOut() {
        _showPerformance.value = false
        _showAyuSettings.value = false
        _selectedChat.value = null
        container.tdEngine.logOut()
    }
}
