package com.linegram.android.data.repository

import com.linegram.android.core.ayu.AyuSettingsStore
import com.linegram.android.core.ayu.LocalMessageHistoryStore
import com.linegram.android.core.ayu.SavedDeletedRecord
import com.linegram.android.core.media.MediaPipeline
import com.linegram.android.core.tdlib.LineTdEngine
import com.linegram.android.core.threading.LineDispatchers
import com.linegram.android.data.model.ChatFolderTab
import com.linegram.android.data.model.ChatListItem
import com.linegram.android.data.model.EditRevision
import com.linegram.android.data.model.MediaKind
import com.linegram.android.data.model.MessageFormatter
import com.linegram.android.data.model.MessageItem
import com.linegram.android.data.model.ReactionChip
import com.linegram.android.nativeaccel.NativeAccel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.util.concurrent.ConcurrentHashMap

/**
 * Off-main-thread repository powering rich Telegram UI + AyuGram features:
 * - Chat folders, live typing actions, online/last-seen status, outbox read ticks
 * - Reactions, forward origin, reply quotes, edit message
 * - Ghost Mode (no read / no typing / no online)
 * - SQLite Anti-Delete persistence & Edit History revisions
 */
class TelegramRepository(
    private val engine: LineTdEngine,
    private val mediaPipeline: MediaPipeline,
    private val ayuStore: AyuSettingsStore,
    private val historyStore: LocalMessageHistoryStore
) {
    private val scope = CoroutineScope(SupervisorJob() + LineDispatchers.tdEngine)

    private val chatsMap = ConcurrentHashMap<Long, TdApi.Chat>()
    private val usersMap = ConcurrentHashMap<Long, TdApi.User>()
    private val messagesByChat = ConcurrentHashMap<Long, MutableMap<Long, TdApi.Message>>()
    private val deletedOverlayByChat = ConcurrentHashMap<Long, MutableMap<Long, SavedDeletedRecord>>()
    private val editCountsByChat = ConcurrentHashMap<Long, MutableMap<Long, Int>>()
    private val chatActionsMap = ConcurrentHashMap<Long, String>()
    private val chatActionClearJobs = ConcurrentHashMap<Long, Job>()
    private val rebuildMutex = Mutex()

    private val defaultMainTab = ChatFolderTab(id = 0, title = "همه", isMain = true)
    private val defaultArchiveTab = ChatFolderTab(id = -1, title = "بایگانی", isArchive = true)

    private val _foldersFlow = MutableStateFlow(listOf(defaultMainTab, defaultArchiveTab))
    val foldersFlow: StateFlow<List<ChatFolderTab>> = _foldersFlow.asStateFlow()

    private val _activeFolder = MutableStateFlow(defaultMainTab)
    val activeFolder: StateFlow<ChatFolderTab> = _activeFolder.asStateFlow()

    private val _chatsFlow = MutableStateFlow<List<ChatListItem>>(emptyList())
    val chatsFlow: StateFlow<List<ChatListItem>> = _chatsFlow.asStateFlow()

    private val _searchResults = MutableStateFlow<List<ChatListItem>?>(null)
    val searchResults: StateFlow<List<ChatListItem>?> = _searchResults.asStateFlow()

    private val _activeChatMessages = MutableStateFlow<List<MessageItem>>(emptyList())
    val activeChatMessages: StateFlow<List<MessageItem>> = _activeChatMessages.asStateFlow()

    private val _activeChatSubtitle = MutableStateFlow("")
    val activeChatSubtitle: StateFlow<String> = _activeChatSubtitle.asStateFlow()

    private val _activeChatTyping = MutableStateFlow<String?>(null)
    val activeChatTyping: StateFlow<String?> = _activeChatTyping.asStateFlow()

    private val _currentUserLabel = MutableStateFlow<String?>(null)
    val currentUserLabel: StateFlow<String?> = _currentUserLabel.asStateFlow()

    private val _currentUserId = MutableStateFlow(0L)
    val currentUserId: StateFlow<Long> = _currentUserId.asStateFlow()

    private val _fileUpdateTick = MutableStateFlow(0L)
    val fileUpdateTick: StateFlow<Long> = _fileUpdateTick.asStateFlow()

    private val _historyStats = MutableStateFlow(0 to 0)
    val historyStats: StateFlow<Pair<Int, Int>> = _historyStats.asStateFlow()

    @Volatile
    private var openChatId: Long = 0L

    init {
        scope.launch {
            _historyStats.value = historyStore.getHistoryCounts()
        }
        scope.launch {
            engine.updates.collect { update ->
                handleUpdate(update)
            }
        }
        scope.launch {
            ayuStore.settings.collect {
                rebuildChatList()
                if (openChatId != 0L) {
                    rebuildActiveChatMessages()
                    refreshActiveChatSubtitle()
                }
            }
        }
    }

    private suspend fun handleUpdate(update: TdApi.Update) {
        when (update) {
            is TdApi.UpdateChatFolders -> {
                val tabs = mutableListOf(defaultMainTab)
                update.chatFolders?.forEach { info ->
                    val name = info.name?.text?.text.orEmpty().ifBlank { "پوشه" }
                    tabs.add(ChatFolderTab(id = info.id, title = name))
                }
                tabs.add(defaultArchiveTab)
                _foldersFlow.value = tabs
            }
            is TdApi.UpdateNewChat -> {
                chatsMap[update.chat.id] = update.chat
                rebuildChatList()
            }
            is TdApi.UpdateChatLastMessage -> {
                val chat = chatsMap[update.chatId] ?: return
                chat.lastMessage = update.lastMessage
                val pos = update.positions
                if (pos != null) chat.positions = pos
                rebuildChatList()
            }
            is TdApi.UpdateChatPosition -> {
                val chat = chatsMap[update.chatId] ?: return
                val updated = chat.positions
                    .filterNot { isSameList(it.list, update.position.list) }
                    .toMutableList()
                if (update.position.order != 0L) {
                    updated.add(update.position)
                }
                chat.positions = updated.toTypedArray()
                rebuildChatList()
            }
            is TdApi.UpdateChatReadInbox -> {
                val chat = chatsMap[update.chatId] ?: return
                chat.lastReadInboxMessageId = update.lastReadInboxMessageId
                chat.unreadCount = update.unreadCount
                rebuildChatList()
            }
            is TdApi.UpdateChatReadOutbox -> {
                val chat = chatsMap[update.chatId] ?: return
                chat.lastReadOutboxMessageId = update.lastReadOutboxMessageId
                rebuildChatList()
                if (update.chatId == openChatId) {
                    rebuildActiveChatMessages()
                }
            }
            is TdApi.UpdateChatTitle -> {
                val chat = chatsMap[update.chatId] ?: return
                chat.title = update.title
                rebuildChatList()
            }
            is TdApi.UpdateChatPhoto -> {
                val chat = chatsMap[update.chatId] ?: return
                chat.photo = update.photo
                rebuildChatList()
            }
            is TdApi.UpdateUser -> {
                usersMap[update.user.id] = update.user
                if (openChatId != 0L) refreshActiveChatSubtitle()
            }
            is TdApi.UpdateUserStatus -> {
                val user = usersMap[update.userId]
                if (user != null) {
                    user.status = update.status
                    rebuildChatList()
                    if (openChatId != 0L) refreshActiveChatSubtitle()
                }
            }
            is TdApi.UpdateChatAction -> {
                handleChatAction(update)
            }
            is TdApi.UpdateNewMessage -> {
                val msg = update.message
                val chatMsgs = messagesByChat.getOrPut(msg.chatId) { ConcurrentHashMap() }
                chatMsgs[msg.id] = msg
                if (msg.chatId == openChatId) {
                    rebuildActiveChatMessages()
                }
            }
            is TdApi.UpdateMessageContent -> {
                val chatMsgs = messagesByChat[update.chatId]
                val existing = chatMsgs?.get(update.messageId)
                if (existing != null) {
                    if (ayuStore.settings.value.saveEditHistory) {
                        val oldText = MessageFormatter.extractPlainText(existing.content)
                        val newText = MessageFormatter.extractPlainText(update.newContent)
                        if (oldText.isNotBlank() && oldText != newText) {
                            historyStore.saveEditRevision(
                                update.chatId,
                                update.messageId,
                                oldText,
                                (System.currentTimeMillis() / 1000L).toInt()
                            )
                            val counts = editCountsByChat.getOrPut(update.chatId) { ConcurrentHashMap() }
                            counts[update.messageId] = (counts[update.messageId] ?: 0) + 1
                            _historyStats.value = historyStore.getHistoryCounts()
                        }
                    }
                    existing.content = update.newContent
                    if (update.chatId == openChatId) {
                        rebuildActiveChatMessages()
                    }
                }
            }
            is TdApi.UpdateMessageEdited -> {
                val existing = messagesByChat[update.chatId]?.get(update.messageId)
                if (existing != null) {
                    existing.editDate = update.editDate
                    if (update.chatId == openChatId) {
                        rebuildActiveChatMessages()
                    }
                }
            }
            is TdApi.UpdateMessageInteractionInfo -> {
                val existing = messagesByChat[update.chatId]?.get(update.messageId)
                if (existing != null) {
                    existing.interactionInfo = update.interactionInfo
                    if (update.chatId == openChatId) {
                        rebuildActiveChatMessages()
                    }
                }
            }
            is TdApi.UpdateMessageSendSucceeded -> {
                val chatMsgs = messagesByChat[update.message.chatId]
                chatMsgs?.remove(update.oldMessageId)
                chatMsgs?.set(update.message.id, update.message)
                if (update.message.chatId == openChatId) {
                    rebuildActiveChatMessages()
                }
            }
            is TdApi.UpdateMessageSendFailed -> {
                val chatMsgs = messagesByChat[update.message.chatId]
                chatMsgs?.remove(update.oldMessageId)
                chatMsgs?.set(update.message.id, update.message)
                if (update.message.chatId == openChatId) {
                    rebuildActiveChatMessages()
                }
            }
            is TdApi.UpdateDeleteMessages -> {
                if (update.isPermanent || update.fromCache) {
                    val chatMsgs = messagesByChat[update.chatId]
                    val saveDeleted = ayuStore.settings.value.saveDeletedMessages && !update.fromCache
                    val deletedMap = deletedOverlayByChat.getOrPut(update.chatId) { ConcurrentHashMap() }
                    update.messageIds.forEach { msgId ->
                        val existing = chatMsgs?.remove(msgId)
                        if (saveDeleted && existing != null) {
                            val record = SavedDeletedRecord(
                                chatId = update.chatId,
                                messageId = msgId,
                                senderName = resolveSenderName(existing.senderId),
                                isOutgoing = existing.isOutgoing,
                                text = MessageFormatter.formatContentPreview(existing.content),
                                caption = "",
                                mediaKind = mediaKindOf(existing.content).name,
                                dateSec = existing.date,
                                deletedAtMs = System.currentTimeMillis()
                            )
                            deletedMap[msgId] = record
                            historyStore.saveDeletedMessage(record)
                        }
                    }
                    if (saveDeleted) {
                        _historyStats.value = historyStore.getHistoryCounts()
                    }
                    if (update.chatId == openChatId) {
                        rebuildActiveChatMessages()
                    }
                }
            }
            is TdApi.UpdateFile -> {
                mediaPipeline.markFileUpdated(update.file)
                val updatedFile = update.file
                var touchedChat = false
                chatsMap.values.forEach { chat ->
                    val photo = chat.photo
                    val small = photo?.small
                    if (photo != null && small != null && small.id == updatedFile.id) {
                        photo.small = updatedFile
                        touchedChat = true
                    }
                }
                if (touchedChat) rebuildChatList()
                if (openChatId != 0L) {
                    var touchedMsg = false
                    messagesByChat[openChatId]?.values?.forEach { msg ->
                        val photo = (msg.content as? TdApi.MessagePhoto)?.photo
                        photo?.sizes?.forEach { size ->
                            if (size.photo.id == updatedFile.id) {
                                size.photo = updatedFile
                                touchedMsg = true
                            }
                        }
                    }
                    if (touchedMsg) rebuildActiveChatMessages()
                }
                _fileUpdateTick.value += 1L
            }
            else -> Unit
        }
    }

    private suspend fun handleChatAction(update: TdApi.UpdateChatAction) {
        val label = when (update.action) {
            is TdApi.ChatActionTyping -> "در حال نوشتن..."
            is TdApi.ChatActionRecordingVoiceNote -> "در حال ضبط صدا..."
            is TdApi.ChatActionUploadingPhoto -> "در حال ارسال عکس..."
            is TdApi.ChatActionUploadingVideo -> "در حال ارسال ویدیو..."
            is TdApi.ChatActionUploadingDocument -> "در حال ارسال فایل..."
            is TdApi.ChatActionCancel -> null
            else -> null
        }

        chatActionClearJobs.remove(update.chatId)?.cancel()
        if (label == null) {
            chatActionsMap.remove(update.chatId)
        } else {
            chatActionsMap[update.chatId] = label
            chatActionClearJobs[update.chatId] = scope.launch {
                delay(6_000)
                chatActionsMap.remove(update.chatId)
                rebuildChatList()
                if (update.chatId == openChatId) {
                    _activeChatTyping.value = null
                }
            }
        }
        rebuildChatList()
        if (update.chatId == openChatId) {
            _activeChatTyping.value = chatActionsMap[update.chatId]
        }
    }

    suspend fun selectFolder(tab: ChatFolderTab) {
        _activeFolder.value = tab
        loadMoreChats(limit = 50)
        rebuildChatList()
    }

    suspend fun loadMe() {
        runCatching {
            val me = engine.send(TdApi.GetMe())
            _currentUserId.value = me.id
            usersMap[me.id] = me
            val fullName = listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" ")
            val handle = me.usernames?.activeUsernames?.firstOrNull()?.let { "@$it" }.orEmpty()
            _currentUserLabel.value = listOf(fullName, handle).filter { it.isNotBlank() }.joinToString(" · ")
        }
    }

    suspend fun openSavedMessages(): ChatListItem? {
        val meId = _currentUserId.value
        if (meId == 0L) return null
        val chat = chatsMap[meId]
            ?: runCatching { engine.send(TdApi.CreatePrivateChat(meId, false)) }.getOrNull()
            ?: return null
        chatsMap[chat.id] = chat
        return toChatListItem(chat, positionForCurrentList(chat))
    }

    suspend fun loadMoreChats(limit: Int = 50) {
        val targetList = currentChatList()
        runCatching { engine.send(TdApi.LoadChats(targetList, limit)) }
        runCatching {
            val chats = engine.send(TdApi.GetChats(targetList, limit))
            for (id in chats.chatIds) {
                if (!chatsMap.containsKey(id)) {
                    runCatching { engine.send(TdApi.GetChat(id)) }
                        .onSuccess { chatsMap[it.id] = it }
                }
            }
            rebuildChatList()
        }
    }

    suspend fun searchChats(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            _searchResults.value = null
            return
        }
        val result: List<ChatListItem> = try {
            val chats = engine.send(TdApi.SearchChats(clean, null, 30))
            val items = mutableListOf<ChatListItem>()
            for (id in chats.chatIds) {
                val chat = chatsMap[id] ?: runCatching { engine.send(TdApi.GetChat(id)) }.getOrNull()
                if (chat != null) {
                    chatsMap[chat.id] = chat
                    items.add(toChatListItem(chat, positionForCurrentList(chat)))
                }
            }
            items
        } catch (_: Throwable) {
            emptyList()
        }
        _searchResults.value = result
    }

    fun clearSearch() {
        _searchResults.value = null
    }

    suspend fun openChat(chatId: Long) {
        openChatId = chatId
        _activeChatTyping.value = chatActionsMap[chatId]
        refreshActiveChatSubtitle()

        // Hydrate AyuGram deleted messages & edit history counts from SQLite.
        val deleted = historyStore.getDeletedMessages(chatId)
        if (deleted.isNotEmpty()) {
            val map = deletedOverlayByChat.getOrPut(chatId) { ConcurrentHashMap() }
            deleted.forEach { map[it.messageId] = it }
        }
        val edits = historyStore.getEditCountsForChat(chatId)
        if (edits.isNotEmpty()) {
            val map = editCountsByChat.getOrPut(chatId) { ConcurrentHashMap() }
            map.putAll(edits)
        }

        runCatching { engine.send(TdApi.OpenChat(chatId)) }
        rebuildActiveChatMessages()
        loadChatHistory(chatId = chatId, fromMessageId = 0L, limit = 50)
    }

    suspend fun closeChat(chatId: Long) {
        if (openChatId == chatId) {
            openChatId = 0L
            _activeChatMessages.value = emptyList()
            _activeChatTyping.value = null
            _activeChatSubtitle.value = ""
        }
        runCatching { engine.send(TdApi.CloseChat(chatId)) }
    }

    suspend fun loadChatHistory(chatId: Long, fromMessageId: Long, limit: Int = 40) {
        runCatching {
            val history = engine.send(
                TdApi.GetChatHistory(chatId, fromMessageId, 0, limit, false)
            )
            val chatMsgs = messagesByChat.getOrPut(chatId) { ConcurrentHashMap() }
            history.messages.forEach { msg -> chatMsgs[msg.id] = msg }
            if (chatId == openChatId) {
                rebuildActiveChatMessages()
                if (!ayuStore.settings.value.effectiveDontRead) {
                    val latestIds = history.messages.take(15).map { it.id }.toLongArray()
                    if (latestIds.isNotEmpty()) {
                        sendViewMessagesInternal(chatId, latestIds)
                    }
                }
            }
        }
    }

    suspend fun forceMarkChatRead(chatId: Long) {
        val ids = messagesByChat[chatId]?.keys?.toLongArray() ?: return
        if (ids.isNotEmpty()) {
            sendViewMessagesInternal(chatId, ids.sortedArrayDescending().take(50).toLongArray())
        }
    }

    suspend fun sendTextMessage(chatId: Long, text: String, replyToMessageId: Long = 0L) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val replyTo = if (replyToMessageId != 0L) {
            TdApi.InputMessageReplyToMessage(replyToMessageId, null, 0, "")
        } else {
            null
        }
        val content = TdApi.InputMessageText(TdApi.FormattedText(clean, null), null, true)
        runCatching {
            val sent = engine.send(
                TdApi.SendMessage(chatId, null, replyTo, null, null, content)
            )
            messagesByChat.getOrPut(chatId) { ConcurrentHashMap() }[sent.id] = sent
            if (ayuStore.settings.value.markReadAfterSend) {
                val ids = messagesByChat[chatId]?.keys?.sortedDescending()?.take(15)?.toLongArray()
                if (ids != null && ids.isNotEmpty()) {
                    sendViewMessagesInternal(chatId, ids)
                }
            }
            if (chatId == openChatId) {
                rebuildActiveChatMessages()
            }
        }
    }

    suspend fun editTextMessage(chatId: Long, messageId: Long, newText: String) {
        val clean = newText.trim()
        if (clean.isEmpty()) return
        val content = TdApi.InputMessageText(TdApi.FormattedText(clean, null), null, true)
        runCatching {
            val updated = engine.send(TdApi.EditMessageText(chatId, messageId, null, content))
            messagesByChat.getOrPut(chatId) { ConcurrentHashMap() }[updated.id] = updated
            if (chatId == openChatId) {
                rebuildActiveChatMessages()
            }
        }
    }

    suspend fun toggleReaction(chatId: Long, messageId: Long, emoji: String, currentlyChosen: Boolean) {
        runCatching {
            if (currentlyChosen) {
                engine.send(TdApi.RemoveMessageReaction(chatId, messageId, TdApi.ReactionTypeEmoji(emoji)))
            } else {
                engine.send(TdApi.AddMessageReaction(chatId, messageId, TdApi.ReactionTypeEmoji(emoji), false, true))
            }
        }
    }

    suspend fun sendTyping(chatId: Long) {
        if (ayuStore.settings.value.effectiveDontSendTyping) return
        runCatching {
            engine.send(TdApi.SendChatAction(chatId, null, "", TdApi.ChatActionTyping()))
        }
    }

    suspend fun deleteMessage(chatId: Long, messageId: Long, revoke: Boolean = true) {
        if (deletedOverlayByChat[chatId]?.containsKey(messageId) == true) {
            deletedOverlayByChat[chatId]?.remove(messageId)
            rebuildActiveChatMessages()
            return
        }
        runCatching {
            engine.send(TdApi.DeleteMessages(chatId, longArrayOf(messageId), revoke))
            messagesByChat[chatId]?.remove(messageId)
            if (chatId == openChatId) {
                rebuildActiveChatMessages()
            }
        }
    }

    suspend fun togglePinChat(chatId: Long, isPinned: Boolean) {
        runCatching {
            engine.send(TdApi.ToggleChatIsPinned(currentChatList(), chatId, isPinned))
        }
    }

    suspend fun getEditHistory(chatId: Long, messageId: Long): List<EditRevision> {
        val showSeconds = ayuStore.settings.value.showSecondsInTime
        return historyStore.getEditHistory(chatId, messageId).map { rec ->
            EditRevision(
                previousText = rec.previousText,
                formattedTime = MessageFormatter.formatMessageTime(rec.editedAtSec, showSeconds)
            )
        }
    }

    suspend fun clearAyuHistory() {
        historyStore.clearAllHistory()
        deletedOverlayByChat.clear()
        editCountsByChat.clear()
        _historyStats.value = 0 to 0
        if (openChatId != 0L) {
            rebuildActiveChatMessages()
        }
    }

    private suspend fun sendViewMessagesInternal(chatId: Long, messageIds: LongArray) {
        runCatching {
            engine.send(TdApi.ViewMessages(chatId, messageIds, null, false))
        }
    }

    private fun currentChatList(): TdApi.ChatList {
        val folder = _activeFolder.value
        return when {
            folder.isMain -> TdApi.ChatListMain()
            folder.isArchive -> TdApi.ChatListArchive()
            else -> TdApi.ChatListFolder(folder.id)
        }
    }

    private suspend fun rebuildChatList() {
        rebuildMutex.withLock {
            val items = withContext(LineDispatchers.frameCritical) {
                chatsMap.values
                    .mapNotNull { chat ->
                        val pos = positionForCurrentList(chat)
                        if (pos == null || pos.order == 0L) null
                        else toChatListItem(chat, pos)
                    }
                    .sortedByDescending { it.order }
            }
            _chatsFlow.value = items
        }
    }

    private suspend fun rebuildActiveChatMessages() {
        val chatId = openChatId
        if (chatId == 0L) return
        val chat = chatsMap[chatId]
        val lastReadOutbox = chat?.lastReadOutboxMessageId ?: 0L
        val settings = ayuStore.settings.value
        val chatMsgsMap = messagesByChat[chatId]
        val liveList = chatMsgsMap?.values?.toList().orEmpty()
        val liveIds = liveList.map { it.id }.toHashSet()
        val deletedList = if (settings.saveDeletedMessages) {
            deletedOverlayByChat[chatId]?.values?.filterNot { liveIds.contains(it.messageId) }.orEmpty()
        } else {
            emptyList()
        }
        val editCounts = editCountsByChat[chatId]

        val items = withContext(LineDispatchers.frameCritical) {
            val mappedLive = liveList.map { msg ->
                toMessageItem(
                    msg = msg,
                    chatMsgsMap = chatMsgsMap,
                    lastReadOutbox = lastReadOutbox,
                    showSeconds = settings.showSecondsInTime,
                    editHistoryCount = editCounts?.get(msg.id) ?: 0,
                    deletedMark = settings.deletedMarkText
                )
            }
            val mappedDeleted = deletedList.map { rec ->
                MessageItem(
                    id = rec.messageId,
                    chatId = rec.chatId,
                    senderName = rec.senderName,
                    isOutgoing = rec.isOutgoing,
                    text = rec.text,
                    mediaCaption = rec.caption,
                    mediaType = runCatching { MediaKind.valueOf(rec.mediaKind) }.getOrDefault(MediaKind.NONE),
                    mediaMeta = "",
                    photoFile = null,
                    minithumbnail = null,
                    photoWidth = 0,
                    photoHeight = 0,
                    dateEpochSec = rec.dateSec,
                    dateGroupHeader = MessageFormatter.formatDateGroupHeader(rec.dateSec),
                    formattedTime = MessageFormatter.formatMessageTime(rec.dateSec, settings.showSecondsInTime),
                    replyToMessageId = 0L,
                    replySender = null,
                    replySnippet = null,
                    forwardedFrom = null,
                    isReadByPeer = false,
                    isEdited = false,
                    editHistoryCount = editCounts?.get(rec.messageId) ?: 0,
                    isDeletedLocally = true,
                    deletedMark = settings.deletedMarkText,
                    reactions = emptyList(),
                    isSending = false,
                    isFailed = false
                )
            }
            (mappedLive + mappedDeleted)
                .sortedByDescending { it.dateEpochSec.toLong() * 1_000_000L + (it.id and 0xFFFFFL) }
        }
        if (openChatId == chatId) {
            _activeChatMessages.value = items
        }
    }

    private fun refreshActiveChatSubtitle() {
        val chat = chatsMap[openChatId] ?: return
        val base = when (val type = chat.type) {
            is TdApi.ChatTypePrivate -> {
                if (type.userId == _currentUserId.value) "پیام‌های ذخیره‌شده"
                else formatUserStatus(usersMap[type.userId]?.status)
            }
            is TdApi.ChatTypeSecret -> formatUserStatus(usersMap[type.userId]?.status)
            is TdApi.ChatTypeSupergroup -> if (type.isChannel) "کانال" else "گروه"
            is TdApi.ChatTypeBasicGroup -> "گروه"
            else -> ""
        }
        val showId = ayuStore.settings.value.showPeerIds
        _activeChatSubtitle.value = if (showId) {
            listOf(base, "ID: ${chat.id}").filter { it.isNotBlank() }.joinToString(" · ")
        } else {
            base
        }
    }

    private fun formatUserStatus(status: TdApi.UserStatus?): String {
        return when (status) {
            is TdApi.UserStatusOnline -> "آنلاین"
            is TdApi.UserStatusRecently -> "اخیراً آنلاین"
            is TdApi.UserStatusOffline -> {
                val time = MessageFormatter.formatChatListTime(status.wasOnline)
                if (time.isNotBlank()) "آخرین بازدید $time" else "آفلاین"
            }
            else -> "آفلاین"
        }
    }

    private fun positionForCurrentList(chat: TdApi.Chat): TdApi.ChatPosition? {
        val folder = _activeFolder.value
        return chat.positions.firstOrNull { pos ->
            when {
                folder.isMain -> pos.list is TdApi.ChatListMain
                folder.isArchive -> pos.list is TdApi.ChatListArchive
                else -> (pos.list as? TdApi.ChatListFolder)?.chatFolderId == folder.id
            }
        }
    }

    private fun isSameList(a: TdApi.ChatList?, b: TdApi.ChatList?): Boolean {
        if (a == null || b == null) return false
        return if (a is TdApi.ChatListFolder && b is TdApi.ChatListFolder) {
            a.chatFolderId == b.chatFolderId
        } else {
            a::class == b::class
        }
    }

    private fun toChatListItem(chat: TdApi.Chat, position: TdApi.ChatPosition?): ChatListItem {
        val isSaved = chat.id == _currentUserId.value && _currentUserId.value != 0L
        val title = if (isSaved) "پیام‌های ذخیره‌شده" else chat.title.ifBlank { "بدون نام" }
        val isChannel = (chat.type as? TdApi.ChatTypeSupergroup)?.isChannel == true
        val isSecret = chat.type is TdApi.ChatTypeSecret
        val isOnline = when (val type = chat.type) {
            is TdApi.ChatTypePrivate -> !isSaved && usersMap[type.userId]?.status is TdApi.UserStatusOnline
            is TdApi.ChatTypeSecret -> usersMap[type.userId]?.status is TdApi.UserStatusOnline
            else -> false
        }
        val lastMsg = chat.lastMessage
        val isLastOutgoing = lastMsg?.isOutgoing == true
        val isLastRead = isLastOutgoing && lastMsg != null && lastMsg.id <= chat.lastReadOutboxMessageId
        val isLastSending = lastMsg?.sendingState is TdApi.MessageSendingStatePending

        return ChatListItem(
            id = chat.id,
            title = title,
            initials = MessageFormatter.extractInitials(title),
            accentIndex = NativeAccel.accentIndex(chat.id, 8),
            previewText = MessageFormatter.formatContentPreview(lastMsg?.content),
            formattedTime = lastMsg?.date?.let { MessageFormatter.formatChatListTime(it) }.orEmpty(),
            unreadCount = chat.unreadCount,
            isPinned = position?.isPinned == true,
            isChannel = isChannel,
            isSecret = isSecret,
            isOnline = isOnline,
            typingLabel = chatActionsMap[chat.id],
            isLastOutgoing = isLastOutgoing,
            isLastRead = isLastRead,
            isLastSending = isLastSending,
            peerIdText = if (ayuStore.settings.value.showPeerIds) chat.id.toString() else "",
            order = position?.order ?: 0L,
            photoFile = chat.photo?.small,
            minithumbnail = chat.photo?.minithumbnail,
            lastMessageId = lastMsg?.id ?: 0L
        )
    }

    private fun toMessageItem(
        msg: TdApi.Message,
        chatMsgsMap: MutableMap<Long, TdApi.Message>?,
        lastReadOutbox: Long,
        showSeconds: Boolean,
        editHistoryCount: Int,
        deletedMark: String
    ): MessageItem {
        val senderName = resolveSenderName(msg.senderId)
        var text = ""
        var mediaCaption = ""
        var mediaMeta = ""
        val mediaKind = mediaKindOf(msg.content)
        var photoFile: TdApi.File? = null
        var minithumb: TdApi.Minithumbnail? = null
        var photoW = 0
        var photoH = 0

        when (val content = msg.content) {
            is TdApi.MessageText -> text = content.text?.text.orEmpty()
            is TdApi.MessagePhoto -> {
                mediaCaption = content.caption?.text.orEmpty()
                minithumb = content.photo?.minithumbnail
                val best = content.photo?.sizes
                    ?.sortedBy { it.width * it.height }
                    ?.firstOrNull { it.width >= 600 }
                    ?: content.photo?.sizes?.lastOrNull()
                photoFile = best?.photo
                photoW = best?.width ?: 0
                photoH = best?.height ?: 0
            }
            is TdApi.MessageVideo -> {
                mediaCaption = content.caption?.text.orEmpty()
                text = "ویدیو"
                val dur = MessageFormatter.formatDuration(content.video?.duration ?: 0)
                val size = MessageFormatter.formatFileSize(content.video?.video?.size ?: 0L)
                mediaMeta = listOf(dur, size).filter { it.isNotBlank() }.joinToString(" · ")
            }
            is TdApi.MessageVoiceNote -> {
                mediaCaption = content.caption?.text.orEmpty()
                text = "پیام صوتی"
                mediaMeta = MessageFormatter.formatDuration(content.voiceNote?.duration ?: 0)
            }
            is TdApi.MessageDocument -> {
                mediaCaption = content.caption?.text.orEmpty()
                text = content.document?.fileName.orEmpty().ifBlank { "فایل" }
                mediaMeta = MessageFormatter.formatFileSize(content.document?.document?.size ?: 0L)
            }
            is TdApi.MessageSticker -> {
                text = "${content.sticker?.emoji.orEmpty()} استیکر".trim()
            }
            is TdApi.MessageAnimation -> {
                mediaCaption = content.caption?.text.orEmpty()
                text = "گیف"
            }
            is TdApi.MessageAudio -> {
                mediaCaption = content.caption?.text.orEmpty()
                text = content.audio?.title.orEmpty().ifBlank { "موزیک" }
                mediaMeta = MessageFormatter.formatDuration(content.audio?.duration ?: 0)
            }
            else -> text = MessageFormatter.formatContentPreview(content)
        }

        val replyId = (msg.replyTo as? TdApi.MessageReplyToMessage)?.messageId ?: 0L
        val repliedMsg = if (replyId != 0L) chatMsgsMap?.get(replyId) else null
        val replySender = repliedMsg?.let { resolveSenderName(it.senderId) }
        val replySnippet = repliedMsg?.let { MessageFormatter.formatContentPreview(it.content) }

        val forwardedFrom = resolveForwardOrigin(msg.forwardInfo?.origin)
        val reactions = msg.interactionInfo?.reactions?.reactions?.mapNotNull { r ->
            val emoji = (r.type as? TdApi.ReactionTypeEmoji)?.emoji ?: return@mapNotNull null
            ReactionChip(emoji = emoji, count = r.totalCount, isChosen = r.isChosen)
        }.orEmpty()

        return MessageItem(
            id = msg.id,
            chatId = msg.chatId,
            senderName = senderName,
            isOutgoing = msg.isOutgoing,
            text = text,
            mediaCaption = mediaCaption,
            mediaType = mediaKind,
            mediaMeta = mediaMeta,
            photoFile = photoFile,
            minithumbnail = minithumb,
            photoWidth = photoW,
            photoHeight = photoH,
            dateEpochSec = msg.date,
            dateGroupHeader = MessageFormatter.formatDateGroupHeader(msg.date),
            formattedTime = MessageFormatter.formatMessageTime(msg.date, showSeconds),
            replyToMessageId = replyId,
            replySender = replySender,
            replySnippet = replySnippet,
            forwardedFrom = forwardedFrom,
            isReadByPeer = msg.isOutgoing && msg.id <= lastReadOutbox && lastReadOutbox != 0L,
            isEdited = msg.editDate > 0,
            editHistoryCount = editHistoryCount,
            isDeletedLocally = false,
            deletedMark = deletedMark,
            reactions = reactions,
            isSending = msg.sendingState is TdApi.MessageSendingStatePending,
            isFailed = msg.sendingState is TdApi.MessageSendingStateFailed
        )
    }

    private fun resolveForwardOrigin(origin: TdApi.MessageOrigin?): String? {
        return when (origin) {
            is TdApi.MessageOriginUser -> {
                val user = usersMap[origin.senderUserId]
                user?.let { listOf(it.firstName, it.lastName).filter { p -> p.isNotBlank() }.joinToString(" ") }
                    ?: "کاربر"
            }
            is TdApi.MessageOriginHiddenUser -> origin.senderName.ifBlank { "کاربر مخفی" }
            is TdApi.MessageOriginChat -> chatsMap[origin.senderChatId]?.title ?: "گروه"
            is TdApi.MessageOriginChannel -> chatsMap[origin.chatId]?.title ?: "کانال"
            else -> null
        }
    }

    private fun mediaKindOf(content: TdApi.MessageContent?): MediaKind = when (content) {
        is TdApi.MessageText -> MediaKind.NONE
        is TdApi.MessagePhoto -> MediaKind.PHOTO
        is TdApi.MessageVideo -> MediaKind.VIDEO
        is TdApi.MessageVoiceNote -> MediaKind.VOICE
        is TdApi.MessageDocument -> MediaKind.DOCUMENT
        is TdApi.MessageSticker -> MediaKind.STICKER
        is TdApi.MessageAnimation -> MediaKind.ANIMATION
        is TdApi.MessageAudio -> MediaKind.AUDIO
        else -> MediaKind.OTHER
    }

    private fun resolveSenderName(sender: TdApi.MessageSender?): String {
        return when (sender) {
            is TdApi.MessageSenderUser -> {
                val user = usersMap[sender.userId]
                if (user != null) {
                    listOf(user.firstName, user.lastName).filter { it.isNotBlank() }.joinToString(" ")
                } else {
                    "کاربر"
                }
            }
            is TdApi.MessageSenderChat -> chatsMap[sender.chatId]?.title.orEmpty().ifBlank { "کانال" }
            else -> ""
        }
    }
}
