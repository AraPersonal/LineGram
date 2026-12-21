package com.linegram.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.linegram.android.ui.screens.ApiConfigScreen
import com.linegram.android.ui.screens.AuthScreen
import com.linegram.android.ui.screens.ChatDetailScreen
import com.linegram.android.ui.screens.ChatListScreen
import com.linegram.android.ui.screens.PerformanceScreen
import com.linegram.android.ui.theme.LineGramTheme
import org.drinkless.tdlib.TdApi

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            LineGramTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    val creds by viewModel.credentials.collectAsState()
                    val forceConfig by viewModel.forceApiConfig.collectAsState()
                    val authState by viewModel.authState.collectAsState()
                    val connectionState by viewModel.connectionState.collectAsState()
                    val chats by viewModel.chats.collectAsState()
                    val searchResults by viewModel.searchResults.collectAsState()
                    val folderFilter by viewModel.folderFilter.collectAsState()
                    val selectedChat by viewModel.selectedChat.collectAsState()
                    val messages by viewModel.activeMessages.collectAsState()
                    val showPerf by viewModel.showPerformance.collectAsState()
                    val perfSettings by viewModel.perfSettings.collectAsState()
                    val fileTick by viewModel.fileUpdateTick.collectAsState()
                    val userLabel by viewModel.userLabel.collectAsState()
                    val authBusy by viewModel.authBusy.collectAsState()
                    val uiError by viewModel.uiError.collectAsState()

                    when {
                        forceConfig || !creds.isValid -> {
                            ApiConfigScreen(
                                initialApiId = creds.apiId,
                                initialApiHash = creds.apiHash,
                                onSave = { id, hash -> viewModel.saveApiCredentials(id, hash) }
                            )
                        }

                        showPerf -> {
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

                        authState !is TdApi.AuthorizationStateReady -> {
                            AuthScreen(
                                authState = authState,
                                isBusy = authBusy,
                                errorMessage = uiError,
                                onSubmitPhone = { viewModel.submitPhone(it) },
                                onSubmitCode = { viewModel.submitCode(it) },
                                onSubmitPassword = { viewModel.submitPassword(it) },
                                onEditApiCredentials = { viewModel.openApiConfig() }
                            )
                        }

                        selectedChat != null -> {
                            BackHandler { viewModel.closeChat() }
                            ChatDetailScreen(
                                chat = selectedChat!!,
                                messages = messages,
                                fileUpdateTick = fileTick,
                                mediaPipeline = viewModel.mediaPipeline,
                                onBack = { viewModel.closeChat() },
                                onLoadOlder = { viewModel.loadOlderMessages(it) },
                                onSendMessage = { text, replyId -> viewModel.sendMessage(text, replyId) },
                                onTyping = { viewModel.sendTyping() },
                                onDeleteMessage = { viewModel.deleteMessage(it) }
                            )
                        }

                        else -> {
                            ChatListScreen(
                                chats = chats,
                                searchResults = searchResults,
                                folderFilter = folderFilter,
                                connectionState = connectionState,
                                fileUpdateTick = fileTick,
                                mediaPipeline = viewModel.mediaPipeline,
                                onSelectChat = { viewModel.openChat(it) },
                                onFolderChange = { viewModel.selectFolder(it) },
                                onSearchQueryChange = { viewModel.onSearchQueryChanged(it) },
                                onLoadMore = { viewModel.loadMoreChats() },
                                onOpenPerformance = { viewModel.openPerformance() }
                            )
                        }
                    }
                }
            }
        }
    }
}
