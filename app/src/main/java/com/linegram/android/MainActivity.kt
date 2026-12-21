package com.linegram.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.linegram.android.ui.screens.ApiConfigScreen
import com.linegram.android.ui.screens.AuthScreen
import com.linegram.android.ui.screens.AyuSettingsScreen
import com.linegram.android.ui.screens.ChatDetailScreen
import com.linegram.android.ui.screens.ChatListScreen
import com.linegram.android.ui.screens.PerformanceScreen
import com.linegram.android.ui.theme.LineGramTheme
import org.drinkless.tdlib.TdApi

private enum class LineScreen(val depth: Int) {
    API_CONFIG(0),
    AUTH(1),
    CHAT_LIST(2),
    CHAT_DETAIL(3),
    AYU_SETTINGS(4),
    PERFORMANCE(4)
}

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val ayuSettings by viewModel.ayuSettings.collectAsState()

            LineGramTheme(themeMode = ayuSettings.themeMode) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    val creds by viewModel.credentials.collectAsState()
                    val forceConfig by viewModel.forceApiConfig.collectAsState()
                    val authState by viewModel.authState.collectAsState()
                    val connectionState by viewModel.connectionState.collectAsState()
                    val chats by viewModel.chats.collectAsState()
                    val searchResults by viewModel.searchResults.collectAsState()
                    val folders by viewModel.folders.collectAsState()
                    val activeFolder by viewModel.activeFolder.collectAsState()
                    val selectedChat by viewModel.selectedChat.collectAsState()
                    val messages by viewModel.activeMessages.collectAsState()
                    val chatSubtitle by viewModel.activeChatSubtitle.collectAsState()
                    val chatTyping by viewModel.activeChatTyping.collectAsState()
                    val showPerf by viewModel.showPerformance.collectAsState()
                    val showAyu by viewModel.showAyuSettings.collectAsState()
                    val perfSettings by viewModel.perfSettings.collectAsState()
                    val historyStats by viewModel.historyStats.collectAsState()
                    val fileTick by viewModel.fileUpdateTick.collectAsState()
                    val userLabel by viewModel.userLabel.collectAsState()
                    val authBusy by viewModel.authBusy.collectAsState()
                    val uiError by viewModel.uiError.collectAsState()

                    val currentScreen = when {
                        forceConfig || !creds.isValid -> LineScreen.API_CONFIG
                        showAyu -> LineScreen.AYU_SETTINGS
                        showPerf -> LineScreen.PERFORMANCE
                        authState !is TdApi.AuthorizationStateReady -> LineScreen.AUTH
                        selectedChat != null -> LineScreen.CHAT_DETAIL
                        else -> LineScreen.CHAT_LIST
                    }

                    // Telegram-style horizontal slide + parallax fade screen transitions
                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = {
                            val forward = targetState.depth >= initialState.depth
                            val spec = tween<androidx.compose.ui.unit.IntOffset>(260, easing = FastOutSlowInEasing)
                            val fadeSpec = tween<Float>(220)
                            if (forward) {
                                (slideInHorizontally(spec) { -it } + fadeIn(fadeSpec)) togetherWith
                                    (slideOutHorizontally(spec) { it / 3 } + fadeOut(fadeSpec))
                            } else {
                                (slideInHorizontally(spec) { it / 3 } + fadeIn(fadeSpec)) togetherWith
                                    (slideOutHorizontally(spec) { -it } + fadeOut(fadeSpec))
                            }
                        },
                        label = "line_screen_nav"
                    ) { screen ->
                        when (screen) {
                            LineScreen.API_CONFIG -> ApiConfigScreen(
                                initialApiId = creds.apiId,
                                initialApiHash = creds.apiHash,
                                onSave = { id, hash -> viewModel.saveApiCredentials(id, hash) }
                            )

                            LineScreen.AYU_SETTINGS -> {
                                BackHandler { viewModel.closeAyuSettings() }
                                AyuSettingsScreen(
                                    settings = ayuSettings,
                                    historyStats = historyStats,
                                    onBack = { viewModel.closeAyuSettings() },
                                    onUpdate = { viewModel.updateAyuSettings(it) },
                                    onClearHistory = { viewModel.clearAyuHistory() }
                                )
                            }

                            LineScreen.PERFORMANCE -> {
                                BackHandler { viewModel.closePerformance() }
                                PerformanceScreen(
                                    stats = viewModel.performanceStats(),
                                    settings = perfSettings,
                                    userLabel = userLabel,
                                    onBack = { viewModel.closePerformance() },
                                    onToggleLowRam = { viewModel.setLowRamMode(it) },
                                    onTogglePauseOffscreen = { viewModel.setPauseOffscreenAnimations(it) },
                                    onToggleAutoThumbs = { viewModel.setAutoDownloadThumbnails(it) },
                                    onClearCache = { viewModel.clearRamCache() },
                                    onEditApiCredentials = { viewModel.openApiConfig() },
                                    onLogOut = { viewModel.logOut() }
                                )
                            }

                            LineScreen.AUTH -> AuthScreen(
                                authState = authState,
                                isBusy = authBusy,
                                errorMessage = uiError,
                                onSubmitPhone = { viewModel.submitPhone(it) },
                                onSubmitCode = { viewModel.submitCode(it) },
                                onSubmitPassword = { viewModel.submitPassword(it) },
                                onEditApiCredentials = { viewModel.openApiConfig() }
                            )

                            LineScreen.CHAT_DETAIL -> {
                                val chat = selectedChat
                                if (chat != null) {
                                    BackHandler { viewModel.closeChat() }
                                    ChatDetailScreen(
                                        chat = chat,
                                        subtitle = chatSubtitle,
                                        typingLabel = chatTyping,
                                        messages = messages,
                                        ayuSettings = ayuSettings,
                                        pauseOffscreenAnim = perfSettings.pauseOffscreenAnimations,
                                        fileUpdateTick = fileTick,
                                        mediaPipeline = viewModel.mediaPipeline,
                                        onBack = { viewModel.closeChat() },
                                        onLoadOlder = { viewModel.loadOlderMessages(it) },
                                        onSendMessage = { text, replyId -> viewModel.sendMessage(text, replyId) },
                                        onEditMessage = { id, newText -> viewModel.editMessage(id, newText) },
                                        onToggleReaction = { id, emoji, chosen -> viewModel.toggleReaction(id, emoji, chosen) },
                                        onTyping = { viewModel.sendTyping() },
                                        onDeleteMessage = { viewModel.deleteMessage(it) },
                                        onForceMarkRead = { viewModel.forceMarkChatRead() },
                                        onLoadEditHistory = { id -> viewModel.loadEditHistory(id) }
                                    )
                                }
                            }

                            LineScreen.CHAT_LIST -> ChatListScreen(
                                chats = chats,
                                searchResults = searchResults,
                                folders = folders,
                                activeFolder = activeFolder,
                                ayuSettings = ayuSettings,
                                pauseOffscreenAnim = perfSettings.pauseOffscreenAnimations,
                                userLabel = userLabel,
                                connectionState = connectionState,
                                fileUpdateTick = fileTick,
                                mediaPipeline = viewModel.mediaPipeline,
                                onSelectChat = { viewModel.openChat(it) },
                                onSelectFolder = { viewModel.selectFolder(it) },
                                onSearchQueryChange = { viewModel.onSearchQueryChanged(it) },
                                onLoadMore = { viewModel.loadMoreChats() },
                                onToggleGhostMode = { viewModel.toggleGhostMode(it) },
                                onOpenSavedMessages = { viewModel.openSavedMessages() },
                                onOpenAyuSettings = { viewModel.openAyuSettings() },
                                onOpenPerformance = { viewModel.openPerformance() },
                                onCycleTheme = { viewModel.cycleTheme() },
                                onLogOut = { viewModel.logOut() }
                            )
                        }
                    }
                }
            }
        }
    }
}
