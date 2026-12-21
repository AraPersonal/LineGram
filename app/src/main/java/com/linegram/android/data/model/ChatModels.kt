package com.linegram.android.data.model

import androidx.compose.runtime.Immutable
import org.drinkless.tdlib.TdApi

enum class MediaKind {
    NONE,
    PHOTO,
    VIDEO,
    VOICE,
    DOCUMENT,
    STICKER,
    ANIMATION,
    AUDIO,
    OTHER
}

enum class ChatFolderFilter {
    MAIN,
    ARCHIVE
}

@Immutable
data class ChatListItem(
    val id: Long,
    val title: String,
    val initials: String,
    val accentIndex: Int,
    val previewText: String,
    val formattedTime: String,
    val unreadCount: Int,
    val isPinned: Boolean,
    val isChannel: Boolean,
    val order: Long,
    val photoFile: TdApi.File?,
    val minithumbnail: TdApi.Minithumbnail?,
    val lastMessageId: Long
)

@Immutable
data class MessageItem(
    val id: Long,
    val chatId: Long,
    val senderName: String,
    val isOutgoing: Boolean,
    val text: String,
    val mediaCaption: String,
    val mediaType: MediaKind,
    val photoFile: TdApi.File?,
    val minithumbnail: TdApi.Minithumbnail?,
    val photoWidth: Int,
    val photoHeight: Int,
    val formattedTime: String,
    val replyToMessageId: Long,
    val isSending: Boolean,
    val isFailed: Boolean
)

@Immutable
data class PerformanceStats(
    val abiInfo: String,
    val is32BitOnly: Boolean,
    val cacheUsageKb: Int,
    val cacheMaxKb: Int,
    val cacheHitRate: Int,
    val loadedLazyModules: List<String>,
    val activeDownloads: Int,
    val lowRamMode: Boolean
)

object MessageFormatter {
    fun extractInitials(title: String): String {
        val parts = title.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts[0].first()}${parts[1].first()}".uppercase()
        }
    }

    fun formatContentPreview(content: TdApi.MessageContent?): String {
        return when (content) {
            is TdApi.MessageText -> content.text?.text.orEmpty().replace('\n', ' ').trim()
            is TdApi.MessagePhoto -> formatWithCaption("عکس", content.caption?.text)
            is TdApi.MessageVideo -> formatWithCaption("ویدیو", content.caption?.text)
            is TdApi.MessageVoiceNote -> formatWithCaption("پیام صوتی", content.caption?.text)
            is TdApi.MessageDocument -> {
                val name = content.document?.fileName.orEmpty().ifBlank { "فایل" }
                formatWithCaption(name, content.caption?.text)
            }
            is TdApi.MessageSticker -> {
                val emoji = content.sticker?.emoji.orEmpty()
                if (emoji.isNotEmpty()) "$emoji استیکر" else "استیکر"
            }
            is TdApi.MessageAnimation -> formatWithCaption("گیف", content.caption?.text)
            is TdApi.MessageAudio -> {
                val title = content.audio?.title.orEmpty().ifBlank { "موزیک" }
                formatWithCaption(title, content.caption?.text)
            }
            is TdApi.MessageLocation -> "موقعیت مکانی"
            is TdApi.MessageContact -> "مخاطب"
            is TdApi.MessagePoll -> "نظرسنجی: ${content.poll?.question?.text.orEmpty()}"
            is TdApi.MessageCall -> "تماس"
            null -> ""
            else -> "پیام"
        }
    }

    private fun formatWithCaption(label: String, caption: String?): String {
        val clean = caption.orEmpty().replace('\n', ' ').trim()
        return if (clean.isEmpty()) label else "$label: $clean"
    }
}
