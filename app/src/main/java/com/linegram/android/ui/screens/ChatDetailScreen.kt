package com.linegram.android.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linegram.android.core.media.MediaPipeline
import com.linegram.android.data.model.ChatListItem
import com.linegram.android.data.model.MediaKind
import com.linegram.android.data.model.MessageItem
import com.linegram.android.ui.components.ChatAvatar

@Composable
fun ChatDetailScreen(
    chat: ChatListItem,
    messages: List<MessageItem>,
    fileUpdateTick: Long,
    mediaPipeline: MediaPipeline,
    onBack: () -> Unit,
    onLoadOlder: (Long) -> Unit,
    onSendMessage: (text: String, replyToId: Long) -> Unit,
    onTyping: () -> Unit,
    onDeleteMessage: (Long) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<MessageItem?>(null) }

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
                            size = 38.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = chat.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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
                    replyTarget?.let { target ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "پاسخ به ${target.senderName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = target.text.ifBlank { target.mediaCaption.ifBlank { "پیام" } },
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { replyTarget = null }) {
                                Icon(Icons.Filled.Close, contentDescription = "لغو پاسخ")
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
                                if (it.isNotEmpty() && it.length % 5 == 1) onTyping()
                            },
                            placeholder = { Text("پیام...") },
                            shape = RoundedCornerShape(24.dp),
                            maxLines = 5,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledIconButton(
                            onClick = {
                                val text = draft.trim()
                                if (text.isNotEmpty()) {
                                    onSendMessage(text, replyTarget?.id ?: 0L)
                                    draft = ""
                                    replyTarget = null
                                }
                            },
                            enabled = draft.isNotBlank(),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "ارسال"
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            reverseLayout = true,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(
                items = messages,
                key = { _, msg -> msg.id },
                contentType = { _, msg -> msg.mediaType }
            ) { index, msg ->
                if (index >= messages.size - 8 && messages.isNotEmpty()) {
                    val oldestId = messages.last().id
                    LaunchedEffect(oldestId) {
                        onLoadOlder(oldestId)
                    }
                }

                MessageBubble(
                    message = msg,
                    isChannel = chat.isChannel,
                    mediaPipeline = mediaPipeline,
                    fileUpdateTick = fileUpdateTick,
                    onReply = { replyTarget = msg },
                    onDelete = { onDeleteMessage(msg.id) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: MessageItem,
    isChannel: Boolean,
    mediaPipeline: MediaPipeline,
    fileUpdateTick: Long,
    onReply: () -> Unit,
    onDelete: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var menuExpanded by remember { mutableStateOf(false) }

    val alignment = if (message.isOutgoing) Alignment.End else Alignment.Start
    val bubbleColor = if (message.isOutgoing) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = if (message.isOutgoing) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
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
        Box {
            Surface(
                color = bubbleColor,
                shape = shape,
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = { menuExpanded = true }
                    )
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (!message.isOutgoing && !isChannel && message.senderName.isNotBlank()) {
                        Text(
                            text = message.senderName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }

                    if (message.mediaType == MediaKind.PHOTO) {
                        ProgressivePhoto(
                            message = message,
                            mediaPipeline = mediaPipeline,
                            fileUpdateTick = fileUpdateTick
                        )
                        if (message.mediaCaption.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = message.mediaCaption,
                                style = MaterialTheme.typography.bodyLarge,
                                color = textColor
                            )
                        }
                    } else if (message.text.isNotBlank()) {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val suffix = when {
                            message.isFailed -> " · خطا"
                            message.isSending -> " · ..."
                            else -> ""
                        }
                        Text(
                            text = "${message.formattedTime}$suffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor.copy(alpha = 0.65f)
                        )
                    }
                }
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("پاسخ") },
                    onClick = {
                        menuExpanded = false
                        onReply()
                    }
                )
                val copyable = message.text.ifBlank { message.mediaCaption }
                if (copyable.isNotBlank()) {
                    DropdownMenuItem(
                        text = { Text("کپی متن") },
                        onClick = {
                            clipboard.setText(AnnotatedString(copyable))
                            menuExpanded = false
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text("حذف") },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun ProgressivePhoto(
    message: MessageItem,
    mediaPipeline: MediaPipeline,
    fileUpdateTick: Long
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
