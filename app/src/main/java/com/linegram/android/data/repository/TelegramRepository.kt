package com.linegram.android.data.repository

import com.linegram.android.core.media.MediaPipeline
import com.linegram.android.core.tdlib.LineTdEngine
import com.linegram.android.core.threading.LineDispatchers
import com.linegram.android.data.model.ChatFolderFilter
import com.linegram.android.data.model.ChatListItem
import com.linegram.android.data.model.MediaKind
import com.linegram.android.data.model.MessageFormatter
import com.linegram.android.data.model.MessageItem
import com.linegram.android.nativeaccel.NativeAccel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Off-main-thread repository transforming raw TDLib updates into @Immutable UI snapshots.
 * Zero parsing or date formatting runs inside Compose layout/measure phases.
 */
class TelegramRepository(
    private val engine: LineTdEngine,
    private val mediaPipeline: MediaPipeline
) {
    private val scope = CoroutineScope(SupervisorJob() + LineDispatchers.tdEngine)

    private val chatsMap = ConcurrentHashMap<Long, TdApi.Chat>()
    private val usersMap = ConcurrentHashMap<Long, TdApi.User>()
    private val messagesByChat = ConcurrentHashMap<Long, MutableMap<Long, TdApi.Message>>()
    private val rebuildMutex = Mutex()

    private val _folderFilter = MutableStateFlow(ChatFolderFilter.MAIN)
    val folderFilter: StateFlow<ChatFolderFilter> = _folderFilter.asStateFlow()

    private val _chatsFlow = MutableStateFlow<List<ChatListItem>>(emptyList())
    val chatsFlow: StateFlow<List<ChatListItem>> = _chatsFlow.asStateFlow()

    private val _searchResults = MutableStateFlow<List<ChatListItem>?>(null)
    val searchResults: StateFlow<List<ChatListItem>?> = _searchResults.asStateFlow()

    private val _activeChatMessages = MutableStateFlow<List<MessageItem>>(emptyList())
    val activeChatMessages: StateFlow<List<MessageItem>> = _activeChatMessages.asStateFlow()

    private val _currentUserLabel = MutableStateFlow<String?>(null)
    val currentUserLabel: StateFlow<String?> = _currentUserLabel.asStateFlow()

    private val _fileUpdateTick = MutableStateFlow(0L)
    val fileUpdateTick: StateFlow<Long> = _fileUpdateTick.asStateFlow()

    @Volatile
    private var openChatId: Long = 0L

    private val timeFormatLocal = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm", Locale.getDefault())
    }
    private val dateFormatLocal = ThreadLocal.withInitial {
        SimpleDateFormat("dd MMM", Locale.getDefault())
    }

    init {
        scope.launch {
            engine.updates.collect { update ->
                handleUpdate(update)
            }
        }
    }

    private suspend fun handleUpdate(update: TdApi.Update) {
        when (update) {
            is TdApi.UpdateNewChat -> {
                chatsMap[update.chat.id] = update.chat
                rebuildChatList()
            }
            is TdApi.UpdateChatLastMessage -> {
                val chat = chatsMap[update.chatId] ?: return
                chat.lastMessage = update.lastMessage
                if (update.positions != null) {
                    chat.positions = update.positions
                }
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
            }
            is TdApi.UpdateNewMessage -> {
                val msg = update.message
                val chatMsgs = messagesByChat.getOrPut(msg.chatId) { ConcurrentHashMap() }
                chatMsgs[msg.id] = msg
                if (msg.chatId == openChatId) {
                    rebuildActiveChatMessages()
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
                    update.messageIds.forEach { chatMsgs?.remove(it) }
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
                if (touchedChat) {
                    rebuildChatList()
                }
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
                    if (touchedMsg) {
                        rebuildActiveChatMessages()
                    }
                }
                _fileUpdateTick.value += 1L
            }
            else -> Unit
        }
    }

    suspend fun setFolderFilter(filter: ChatFolderFilter) {
        _folderFilter.value = filter
        loadMoreChats(limit = 50)
        rebuildChatList()
    }

    suspend fun loadMe() {
        runCatching {
            val me = engine.send(TdApi.GetMe())
            val fullName = listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" ")
            val handle = me.usernames?.activeUsernames?.firstOrNull()?.let { "@$it" }.orEmpty()
            _currentUserLabel.value = listOf(fullName, handle).filter { it.isNotBlank() }.joinToString(" · ")
        }
    }

    suspend fun loadMoreChats(limit: Int = 50) {
        val targetList = when (_folderFilter.value) {
            ChatFolderFilter.MAIN -> TdApi.ChatListMain()
            ChatFolderFilter.ARCHIVE -> TdApi.ChatListArchive()
        }
        runCatching {
            engine.send(TdApi.LoadChats(targetList, limit))
        }
        runCatching {
            val chats = engine.send(TdApi.GetChats(targetList, limit))
            chats.chatIds.forEach { id ->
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
        runCatching { engine.send(TdApi.OpenChat(chatId)) }
        rebuildActiveChatMessages()
        loadChatHistory(chatId = chatId, fromMessageId = 0L, limit = 50)
    }

    suspend fun closeChat(chatId: Long) {
        if (openChatId == chatId) {
            openChatId = 0L
            _activeChatMessages.value = emptyList()
        }
        runCatching { engine.send(TdApi.CloseChat(chatId)) }
    }

    suspend fun loadChatHistory(chatId: Long, fromMessageId: Long, limit: Int = 40) {
        runCatching {
            val history = engine.send(
                TdApi.GetChatHistory(
                    chatId,
                    fromMessageId,
                    0,
                    limit,
                    false
                )
            )
            val chatMsgs = messagesByChat.getOrPut(chatId) { ConcurrentHashMap() }
            history.messages.forEach { msg ->
                chatMsgs[msg.id] = msg
            }
            if (chatId == openChatId) {
                rebuildActiveChatMessages()
                val latestIds = history.messages.take(10).map { it.id }.toLongArray()
                if (latestIds.isNotEmpty()) {
                    markRead(chatId, latestIds)
                }
            }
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
        val content = TdApi.InputMessageText(
            TdApi.FormattedText(clean, null),
            null,
            true
        )
        runCatching {
            val sent = engine.send(
                TdApi.SendMessage(
                    chatId,
                    null,
                    replyTo,
                    null,
                    null,
                    content
                )
            )
            messagesByChat.getOrPut(chatId) { ConcurrentHashMap() }[sent.id] = sent
            if (chatId == openChatId) {
                rebuildActiveChatMessages()
            }
        }
    }

    suspend fun sendTyping(chatId: Long) {
        runCatching {
            engine.send(TdApi.SendChatAction(chatId, null, "", TdApi.ChatActionTyping()))
        }
    }

    suspend fun deleteMessage(chatId: Long, messageId: Long, revoke: Boolean = true) {
        runCatching {
            engine.send(TdApi.DeleteMessages(chatId, longArrayOf(messageId), revoke))
            messagesByChat[chatId]?.remove(messageId)
            if (chatId == openChatId) {
                rebuildActiveChatMessages()
            }
        }
    }

    suspend fun markRead(chatId: Long, messageIds: LongArray) {
        runCatching {
            engine.send(TdApi.ViewMessages(chatId, messageIds, null, false))
        }
    }

    fun getChatTitle(chatId: Long): String = chatsMap[chatId]?.title.orEmpty()

    fun getChatItem(chatId: Long): ChatListItem? {
        val chat = chatsMap[chatId] ?: return null
        return toChatListItem(chat, positionForCurrentList(chat))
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
        val raw = messagesByChat[chatId]?.values?.toList().orEmpty()
        val items = withContext(LineDispatchers.frameCritical) {
            raw.sortedByDescending { it.date.toLong() * 1_000_000L + (it.id and 0xFFFFFL) }
                .map { msg -> toMessageItem(msg) }
        }
        if (openChatId == chatId) {
            _activeChatMessages.value = items
        }
    }

    private fun positionForCurrentList(chat: TdApi.Chat): TdApi.ChatPosition? {
        val filter = _folderFilter.value
        return chat.positions.firstOrNull { pos ->
            when (filter) {
                ChatFolderFilter.MAIN -> pos.list is TdApi.ChatListMain
                ChatFolderFilter.ARCHIVE -> pos.list is TdApi.ChatListArchive
            }
        }
    }

    private fun isSameList(a: TdApi.ChatList?, b: TdApi.ChatList?): Boolean {
        if (a == null || b == null) return false
        return a::class == b::class
    }

    private fun toChatListItem(chat: TdApi.Chat, position: TdApi.ChatPosition?): ChatListItem {
        val title = chat.title.ifBlank { "بدون نام" }
        val isChannel = (chat.type as? TdApi.ChatTypeSupergroup)?.isChannel == true
        val preview = MessageFormatter.formatContentPreview(chat.lastMessage?.content)
        val formattedTime = chat.lastMessage?.date?.let { formatTimestamp(it) }.orEmpty()

        return ChatListItem(
            id = chat.id,
            title = title,
            initials = MessageFormatter.extractInitials(title),
            accentIndex = NativeAccel.accentIndex(chat.id, 8),
            previewText = preview,
            formattedTime = formattedTime,
            unreadCount = chat.unreadCount,
            isPinned = position?.isPinned == true,
            isChannel = isChannel,
            order = position?.order ?: 0L,
            photoFile = chat.photo?.small,
            minithumbnail = chat.photo?.minithumbnail,
            lastMessageId = chat.lastMessage?.id ?: 0L
        )
    }

    private fun toMessageItem(msg: TdApi.Message): MessageItem {
        val senderName = resolveSenderName(msg.senderId)
        var text = ""
        var mediaCaption = ""
        var mediaKind = MediaKind.NONE
        var photoFile: TdApi.File? = null
        var minithumb: TdApi.Minithumbnail? = null
        var photoW = 0
        var photoH = 0

        when (val content = msg.content) {
            is TdApi.MessageText -> {
                text = content.text?.text.orEmpty()
            }
            is TdApi.MessagePhoto -> {
                mediaKind = MediaKind.PHOTO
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
                mediaKind = MediaKind.VIDEO
                mediaCaption = content.caption?.text.orEmpty()
                text = "ویدیو"
            }
            is TdApi.MessageVoiceNote -> {
                mediaKind = MediaKind.VOICE
                mediaCaption = content.caption?.text.orEmpty()
                val dur = content.voiceNote?.duration ?: 0
                text = "پیام صوتی (${dur}s)"
            }
            is TdApi.MessageDocument -> {
                mediaKind = MediaKind.DOCUMENT
                mediaCaption = content.caption?.text.orEmpty()
                text = content.document?.fileName.orEmpty().ifBlank { "فایل" }
            }
            is TdApi.MessageSticker -> {
                mediaKind = MediaKind.STICKER
                text = "${content.sticker?.emoji.orEmpty()} استیکر".trim()
            }
            is TdApi.MessageAnimation -> {
                mediaKind = MediaKind.ANIMATION
                mediaCaption = content.caption?.text.orEmpty()
                text = "گیف"
            }
            is TdApi.MessageAudio -> {
                mediaKind = MediaKind.AUDIO
                mediaCaption = content.caption?.text.orEmpty()
                text = content.audio?.title.orEmpty().ifBlank { "موزیک" }
            }
            else -> {
                mediaKind = MediaKind.OTHER
                text = MessageFormatter.formatContentPreview(content)
            }
        }

        val replyId = (msg.replyTo as? TdApi.MessageReplyToMessage)?.messageId ?: 0L
        return MessageItem(
            id = msg.id,
            chatId = msg.chatId,
            senderName = senderName,
            isOutgoing = msg.isOutgoing,
            text = text,
            mediaCaption = mediaCaption,
            mediaType = mediaKind,
            photoFile = photoFile,
            minithumbnail = minithumb,
            photoWidth = photoW,
            photoHeight = photoH,
            formattedTime = formatTimestamp(msg.date),
            replyToMessageId = replyId,
            isSending = msg.sendingState is TdApi.MessageSendingStatePending,
            isFailed = msg.sendingState is TdApi.MessageSendingStateFailed
        )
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

    private fun formatTimestamp(unixSeconds: Int): String {
        if (unixSeconds <= 0) return ""
        val millis = unixSeconds.toLong() * 1000L
        val calNow = Calendar.getInstance()
        val calMsg = Calendar.getInstance().apply { timeInMillis = millis }
        val sameDay = calNow.get(Calendar.YEAR) == calMsg.get(Calendar.YEAR) &&
            calNow.get(Calendar.DAY_OF_YEAR) == calMsg.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) {
            timeFormatLocal.get()?.format(Date(millis)).orEmpty()
        } else {
            dateFormatLocal.get()?.format(Date(millis)).orEmpty()
        }
    }
}
