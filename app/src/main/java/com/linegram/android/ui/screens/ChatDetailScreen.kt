package com.linegram.android.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linegram.android.core.ayu.AyuSettings
import com.linegram.android.core.ayu.DoubleTapAction
import com.linegram.android.core.media.MediaPipeline
import com.linegram.android.data.model.ChatListItem
import com.linegram.android.data.model.EditRevision
import com.linegram.android.data.model.MediaKind
import com.linegram.android.data.model.MessageItem
import com.linegram.android.ui.components.ChatAvatar
import com.linegram.android.ui.components.FullScreenPhotoViewer
import com.linegram.android.ui.components.ReadStatusTicks
import com.linegram.android.ui.components.SwipeToReplyContainer
import com.linegram.android.ui.components.TypingDotsIndicator
import com.linegram.android.ui.theme.DeletedBadgeTint
import com.linegram.android.ui.theme.GhostAccent
import kotlinx.coroutines.launch

private val QuickReactions = listOf("❤️", "👍", "🔥", "😂", "😮", "😢")

@Composable
fun ChatDetailScreen(
    chat: ChatListItem,
    subtitle: String,
    typingLabel: String?,
    messages: List<MessageItem>,
    ayuSettings: AyuSettings,
    pauseOffscreenAnim: Boolean,
    fileUpdateTick: Long,
    mediaPipeline: MediaPipeline,
    onBack: () -> Unit,
    onLoadOlder: (Long) -> Unit,
    onSendMessage: (text: String, replyToId: Long) -> Unit,
    onEditMessage: (messageId: Long, newText: String) -> Unit,
    onToggleReaction: (messageId: Long, emoji: String, chosen: Boolean) -> Unit,
    onTyping: () -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onForceMarkRead: () -> Unit,
    onLoadEditHistory: suspend (Long) -> List<EditRevision>
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current

    var draft by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<MessageItem?>(null) }
    var editTarget by remember { mutableStateOf<MessageItem?>(null) }
    var actionTarget by remember { mutableStateOf<MessageItem?>(null) }
    var historyTarget by remember { mutableStateOf<MessageItem?>(null) }
    var editRevisions by remember { mutableStateOf<List<EditRevision>>(emptyList()) }
    var viewerBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }

    val showScrollDown by remember { derivedStateOf { listState.firstVisibleItemIndex > 2 } }
    val sendScale by animateFloatAsState(
        targetValue = if (draft.isNotBlank()) 1f else 0.9f,
        label = "send_btn_scale"
    )

    LaunchedEffect(historyTarget?.id) {
        val target = historyTarget
        if (target != null) {
            editRevisions = onLoadEditHistory(target.id)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "بازگشت"
                            )
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ChatAvatar(
                                chatId = chat.id,
                                initials = chat.initials,
                                accentIndex = chat.accentIndex,
                                photoFile = chat.photoFile,
                                minithumbnail = chat.minithumbnail,
                                mediaPipeline = mediaPipeline,
                                fileUpdateTick = fileUpdateTick,
                                size = 40.dp,
                                isOnline = chat.isOnline
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chat.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (typingLabel != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TypingDotsIndicator(animate = !pauseOffscreenAnim)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = typingLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (chat.isOnline) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        if (ayuSettings.ghostModeEnabled) {
                            Icon(
                                imageVector = Icons.Filled.VisibilityOff,
                                contentDescription = "حالت روح فعال",
                                tint = GhostAccent,
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .size(20.dp)
                            )
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "گزینه‌ها")
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("علامت‌گذاری به‌عنوان خوانده‌شده") },
                                    leadingIcon = { Icon(Icons.Filled.DoneAll, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onForceMarkRead()
                                    }
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AnimatedVisibility(
                            visible = replyTarget != null || editTarget != null,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            val activeEdit = editTarget
                            val activeReply = replyTarget
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (activeEdit != null) Icons.Filled.Edit else Icons.AutoMirrored.Filled.Reply,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (activeEdit != null) "ویرایش پیام" else "پاسخ به ${activeReply?.senderName.orEmpty()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = (activeEdit?.text ?: activeReply?.text ?: activeReply?.mediaCaption).orEmpty().ifBlank { "پیام" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = {
                                    replyTarget = null
                                    if (editTarget != null) {
                                        editTarget = null
                                        draft = ""
                                    }
                                }) {
                                    Icon(Icons.Filled.Close, contentDescription = "لغو")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            OutlinedTextField(
                                value = draft,
                                onValueChange = {
                                    draft = it
                                    if (editTarget == null && it.isNotEmpty() && it.length % 5 == 1) {
                                        onTyping()
                                    }
                                },
                                placeholder = { Text(if (editTarget != null) "متن جدید..." else "پیام...") },
                                shape = RoundedCornerShape(24.dp),
                                maxLines = 5,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            FilledIconButton(
                                onClick = {
                                    val text = draft.trim()
                                    if (text.isNotEmpty()) {
                                        val editing = editTarget
                                        if (editing != null) {
                                            onEditMessage(editing.id, text)
                                            editTarget = null
                                        } else {
                                            onSendMessage(text, replyTarget?.id ?: 0L)
                                            replyTarget = null
                                        }
                                        draft = ""
                                    }
                                },
                                enabled = draft.isNotBlank(),
                                modifier = Modifier
                                    .size(48.dp)
                                    .graphicsLayer {
                                        scaleX = sendScale
                                        scaleY = sendScale
                                    }
                            ) {
                                Icon(
                                    imageVector = if (editTarget != null) Icons.Filled.Check else Icons.AutoMirrored.Filled.Send,
                                    contentDescription = if (editTarget != null) "ذخیره ویرایش" else "ارسال"
                                )
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    reverseLayout = true,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(
                        items = messages,
                        key = { _, msg -> "${msg.id}_${msg.isDeletedLocally}" },
                        contentType = { _, msg -> msg.mediaType }
                    ) { index, msg ->
                        if (index >= messages.size - 8 && messages.isNotEmpty()) {
                            val oldestId = messages.last().id
                            LaunchedEffect(oldestId) { onLoadOlder(oldestId) }
                        }

                        val nextOlder = messages.getOrNull(index + 1)
                        val showDateHeader = nextOlder == null || nextOlder.dateGroupHeader != msg.dateGroupHeader

                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (showDateHeader && msg.dateGroupHeader.isNotBlank()) {
                                DateHeaderPill(text = msg.dateGroupHeader)
                            }
                            SwipeToReplyContainer(
                                enabled = ayuSettings.swipeToReplyEnabled && !msg.isDeletedLocally,
                                onReply = {
                                    editTarget = null
                                    replyTarget = msg
                                }
                            ) {
                                MessageBubble(
                                    message = msg,
                                    isChannel = chat.isChannel,
                                    mediaPipeline = mediaPipeline,
                                    fileUpdateTick = fileUpdateTick,
                                    onPhotoClick = { viewerBitmap = it },
                                    onDoubleTap = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        when (ayuSettings.doubleTapAction) {
                                            DoubleTapAction.REPLY -> {
                                                if (!msg.isDeletedLocally) {
                                                    editTarget = null
                                                    replyTarget = msg
                                                }
                                            }
                                            DoubleTapAction.REACTION -> {
                                                if (!msg.isDeletedLocally) {
                                                    val chosen = msg.reactions.any { it.emoji == "❤️" && it.isChosen }
                                                    onToggleReaction(msg.id, "❤️", chosen)
                                                }
                                            }
                                            DoubleTapAction.COPY -> {
                                                val c = msg.text.ifBlank { msg.mediaCaption }
                                                if (c.isNotBlank()) clipboard.setText(AnnotatedString(c))
                                            }
                                            DoubleTapAction.NONE -> Unit
                                        }
                                    },
                                    onLongPress = { actionTarget = msg },
                                    onReactionClick = { emoji, chosen ->
                                        onToggleReaction(msg.id, emoji, chosen)
                                    },
                                    onEditBadgeClick = {
                                        if (msg.editHistoryCount > 0) {
                                            historyTarget = msg
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Scroll-to-bottom FAB
                AnimatedVisibility(
                    visible = showScrollDown,
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                ) {
                    SmallFloatingActionButton(
                        onClick = { scope.launch { listState.animateScrollToItem(0) } },
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "رفتن به آخرین پیام")
                    }
                }
            }
        }

        // Message Actions Bottom Sheet (Quick Reactions + Reply/Edit/History/Copy/Delete)
        val sheetMsg = actionTarget
        if (sheetMsg != null) {
            ModalBottomSheet(onDismissRequest = { actionTarget = null }) {
                Column(modifier = Modifier.padding(bottom = 24.dp)) {
                    if (!sheetMsg.isDeletedLocally) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            QuickReactions.forEach { emoji ->
                                val alreadyChosen = sheetMsg.reactions.any { it.emoji == emoji && it.isChosen }
                                Surface(
                                    color = if (alreadyChosen) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clickable {
                                            onToggleReaction(sheetMsg.id, emoji, alreadyChosen)
                                            actionTarget = null
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(text = emoji, fontSize = 22.sp)
                                    }
                                }
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    }

                    if (!sheetMsg.isDeletedLocally) {
                        ListItem(
                            headlineContent = { Text("پاسخ") },
                            leadingContent = { Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null) },
                            modifier = Modifier.clickable {
                                editTarget = null
                                replyTarget = sheetMsg
                                actionTarget = null
                            }
                        )
                    }
                    if (sheetMsg.isOutgoing && sheetMsg.mediaType == MediaKind.NONE && !sheetMsg.isDeletedLocally) {
                        ListItem(
                            headlineContent = { Text("ویرایش پیام") },
                            leadingContent = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            modifier = Modifier.clickable {
                                replyTarget = null
                                editTarget = sheetMsg
                                draft = sheetMsg.text
                                actionTarget = null
                            }
                        )
                    }
                    if (sheetMsg.editHistoryCount > 0) {
                        ListItem(
                            headlineContent = { Text("تاریخچه ویرایش‌ها (${sheetMsg.editHistoryCount})") },
                            leadingContent = { Icon(Icons.Filled.History, contentDescription = null) },
                            modifier = Modifier.clickable {
                                historyTarget = sheetMsg
                                actionTarget = null
                            }
                        )
                    }
                    val copyable = sheetMsg.text.ifBlank { sheetMsg.mediaCaption }
                    if (copyable.isNotBlank()) {
                        ListItem(
                            headlineContent = { Text("کپی متن") },
                            leadingContent = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                            modifier = Modifier.clickable {
                                clipboard.setText(AnnotatedString(copyable))
                                actionTarget = null
                            }
                        )
                    }
                    ListItem(
                        headlineContent = {
                            Text(
                                if (sheetMsg.isDeletedLocally) "پاک کردن از آرشیو ضدحذف" else "حذف",
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        },
                        modifier = Modifier.clickable {
                            onDeleteMessage(sheetMsg.id)
                            actionTarget = null
                        }
                    )
                }
            }
        }

        // AyuGram Edit History Timeline Sheet
        val histMsg = historyTarget
        if (histMsg != null) {
            ModalBottomSheet(onDismissRequest = { historyTarget = null }) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text(
                        text = "تاریخچه ویرایش پیام",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("نسخه فعلی", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(histMsg.text.ifBlank { histMsg.mediaCaption }, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    editRevisions.forEach { rev ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(rev.formattedTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(rev.previousText, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }

        // Full-Screen Zoomable Photo Viewer
        AnimatedVisibility(
            visible = viewerBitmap != null,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f)
        ) {
            viewerBitmap?.let { bmp ->
                FullScreenPhotoViewer(bitmap = bmp, onDismiss = { viewerBitmap = null })
            }
        }
    }
}

@Composable
private fun DateHeaderPill(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
            shape = CircleShape
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MessageBubble(
    message: MessageItem,
    isChannel: Boolean,
    mediaPipeline: MediaPipeline,
    fileUpdateTick: Long,
    onPhotoClick: (Bitmap) -> Unit,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit,
    onReactionClick: (String, Boolean) -> Unit,
    onEditBadgeClick: () -> Unit
) {
    val alignment = if (message.isOutgoing) Alignment.End else Alignment.Start
    val bubbleColor = when {
        message.isDeletedLocally -> DeletedBadgeTint.copy(alpha = 0.14f)
        message.isOutgoing -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = when {
        message.isDeletedLocally -> MaterialTheme.colorScheme.onSurface
        message.isOutgoing -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val shape = RoundedCornerShape(
        topStart = 16.dp,
        topEnd = 16.dp,
        bottomStart = if (message.isOutgoing) 16.dp else 4.dp,
        bottomEnd = if (message.isOutgoing) 4.dp else 16.dp
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Surface(
            color = bubbleColor,
            shape = shape,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .then(
                    if (message.isDeletedLocally) {
                        Modifier.border(1.dp, DeletedBadgeTint.copy(alpha = 0.45f), shape)
                    } else {
                        Modifier
                    }
                )
                .combinedClickable(
                    onClick = {},
                    onDoubleClick = onDoubleTap,
                    onLongClick = onLongPress
                )
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                if (!message.isOutgoing && !isChannel && message.senderName.isNotBlank()) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (!message.forwardedFrom.isNullOrBlank()) {
                    Text(
                        text = "فوروارد از ${message.forwardedFrom}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!message.replySnippet.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            if (!message.replySender.isNullOrBlank()) {
                                Text(
                                    text = message.replySender,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = message.replySnippet,
                                style = MaterialTheme.typography.labelMedium,
                                color = textColor.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                when (message.mediaType) {
                    MediaKind.PHOTO -> {
                        ProgressivePhoto(
                            message = message,
                            mediaPipeline = mediaPipeline,
                            fileUpdateTick = fileUpdateTick,
                            onClick = onPhotoClick
                        )
                        if (message.mediaCaption.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(message.mediaCaption, style = MaterialTheme.typography.bodyLarge, color = textColor)
                        }
                    }
                    MediaKind.VOICE, MediaKind.VIDEO, MediaKind.DOCUMENT, MediaKind.AUDIO -> {
                        MediaAttachmentCard(
                            mediaType = message.mediaType,
                            title = message.text,
                            meta = message.mediaMeta,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        if (message.mediaCaption.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(message.mediaCaption, style = MaterialTheme.typography.bodyLarge, color = textColor)
                        }
                    }
                    else -> {
                        if (message.text.isNotBlank()) {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = textColor
                            )
                        }
                    }
                }

                if (message.reactions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        message.reactions.forEach { reaction ->
                            Surface(
                                color = if (reaction.isChosen) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                                },
                                shape = CircleShape,
                                modifier = Modifier.clickable {
                                    onReactionClick(reaction.emoji, reaction.isChosen)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(reaction.emoji, fontSize = 13.sp)
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        reaction.count.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (reaction.isChosen) MaterialTheme.colorScheme.primary else textColor
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (message.isDeletedLocally) {
                        Text(
                            text = message.deletedMark,
                            style = MaterialTheme.typography.labelSmall,
                            color = DeletedBadgeTint,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (message.isEdited) {
                        Text(
                            text = if (message.editHistoryCount > 0) "ویرایش‌شده (${message.editHistoryCount})" else "ویرایش‌شده",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (message.editHistoryCount > 0) MaterialTheme.colorScheme.primary else textColor.copy(alpha = 0.6f),
                            modifier = Modifier.clickable(enabled = message.editHistoryCount > 0, onClick = onEditBadgeClick)
                        )
                    }
                    Text(
                        text = message.formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.65f)
                    )
                    if (message.isOutgoing && !message.isDeletedLocally) {
                        ReadStatusTicks(
                            isSending = message.isSending,
                            isFailed = message.isFailed,
                            isRead = message.isReadByPeer,
                            tint = textColor.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaAttachmentCard(
    mediaType: MediaKind,
    title: String,
    meta: String,
    tint: Color
) {
    val icon = when (mediaType) {
        MediaKind.VOICE -> Icons.Filled.Mic
        MediaKind.VIDEO -> Icons.Filled.Movie
        MediaKind.AUDIO -> Icons.Filled.MusicNote
        else -> Icons.Filled.Description
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meta.isNotBlank()) {
                Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ProgressivePhoto(
    message: MessageItem,
    mediaPipeline: MediaPipeline,
    fileUpdateTick: Long,
    onClick: (Bitmap) -> Unit
) {
    var bitmap by remember(message.id) { mutableStateOf<Bitmap?>(null) }
    val ratio = if (message.photoWidth > 0 && message.photoHeight > 0) {
        (message.photoWidth.toFloat() / message.photoHeight.toFloat()).coerceIn(0.6f, 1.8f)
    } else {
        1.33f
    }

    LaunchedEffect(message.id, message.photoFile?.local?.isDownloadingCompleted, fileUpdateTick) {
        if (bitmap == null && message.minithumbnail != null) {
            mediaPipeline.decodeMinithumbnail("msg:${message.id}", message.minithumbnail)?.let {
                bitmap = it
            }
        }
        message.photoFile?.let { file ->
            mediaPipeline.loadFileBitmap(file, targetSizePx = 720, priority = 24)?.let {
                bitmap = it
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(enabled = bitmap != null) {
                bitmap?.let { if (!it.isRecycled) onClick(it) }
            }
    ) {
        val current = bitmap
        if (current != null && !current.isRecycled) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = message.mediaCaption.ifBlank { "تصویر" },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
