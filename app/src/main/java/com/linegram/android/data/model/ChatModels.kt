package com.linegram.android.data.model

import androidx.compose.runtime.Immutable
import org.drinkless.tdlib.TdApi
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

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

@Immutable
data class ChatFolderTab(
    val id: Int,
    val title: String,
    val isMain: Boolean = false,
    val isArchive: Boolean = false
)

@Immutable
data class ReactionChip(
    val emoji: String,
    val count: Int,
    val isChosen: Boolean
)

@Immutable
data class EditRevision(
    val previousText: String,
    val formattedTime: String
)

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
    val isSecret: Boolean,
    val isOnline: Boolean,
    val typingLabel: String?,
    val isLastOutgoing: Boolean,
    val isLastRead: Boolean,
    val isLastSending: Boolean,
    val peerIdText: String,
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
    val mediaMeta: String,
    val photoFile: TdApi.File?,
    val minithumbnail: TdApi.Minithumbnail?,
    val photoWidth: Int,
    val photoHeight: Int,
    val dateEpochSec: Int,
    val dateGroupHeader: String,
    val formattedTime: String,
    val replyToMessageId: Long,
    val replySender: String?,
    val replySnippet: String?,
    val forwardedFrom: String?,
    val isReadByPeer: Boolean,
    val isEdited: Boolean,
    val editHistoryCount: Int,
    val isDeletedLocally: Boolean,
    val deletedMark: String,
    val reactions: List<ReactionChip>,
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
    private val hmFormat = ThreadLocal.withInitial { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    private val hmsFormat = ThreadLocal.withInitial { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    private val dayMonthFormat = ThreadLocal.withInitial { SimpleDateFormat("dd MMM", Locale.getDefault()) }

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

    fun extractPlainText(content: TdApi.MessageContent?): String {
        return when (content) {
            is TdApi.MessageText -> content.text?.text.orEmpty()
            is TdApi.MessagePhoto -> content.caption?.text.orEmpty()
            is TdApi.MessageVideo -> content.caption?.text.orEmpty()
            is TdApi.MessageVoiceNote -> content.caption?.text.orEmpty()
            is TdApi.MessageDocument -> content.caption?.text.orEmpty()
            is TdApi.MessageAnimation -> content.caption?.text.orEmpty()
            is TdApi.MessageAudio -> content.caption?.text.orEmpty()
            else -> ""
        }
    }

    fun formatMessageTime(unixSeconds: Int, showSeconds: Boolean): String {
        if (unixSeconds <= 0) return ""
        val date = Date(unixSeconds.toLong() * 1000L)
        return if (showSeconds) {
            hmsFormat.get()?.format(date).orEmpty()
        } else {
            hmFormat.get()?.format(date).orEmpty()
        }
    }

    fun formatChatListTime(unixSeconds: Int, nowMillis: Long = System.currentTimeMillis()): String {
        if (unixSeconds <= 0) return ""
        val millis = unixSeconds.toLong() * 1000L
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val calMsg = Calendar.getInstance().apply { timeInMillis = millis }
        val sameDay = calNow.get(Calendar.YEAR) == calMsg.get(Calendar.YEAR) &&
            calNow.get(Calendar.DAY_OF_YEAR) == calMsg.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) {
            hmFormat.get()?.format(Date(millis)).orEmpty()
        } else {
            dayMonthFormat.get()?.format(Date(millis)).orEmpty()
        }
    }

    fun formatDateGroupHeader(unixSeconds: Int, nowMillis: Long = System.currentTimeMillis()): String {
        if (unixSeconds <= 0) return ""
        val millis = unixSeconds.toLong() * 1000L
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val calMsg = Calendar.getInstance().apply { timeInMillis = millis }
        val sameYear = calNow.get(Calendar.YEAR) == calMsg.get(Calendar.YEAR)
        val dayDiff = calNow.get(Calendar.DAY_OF_YEAR) - calMsg.get(Calendar.DAY_OF_YEAR)
        return when {
            sameYear && dayDiff == 0 -> "امروز"
            sameYear && dayDiff == 1 -> "دیروز"
            else -> dayMonthFormat.get()?.format(Date(millis)).orEmpty()
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        return when {
            bytes < 1024L -> "${bytes} B"
            bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    fun formatDuration(seconds: Int): String {
        if (seconds <= 0) return "0:00"
        val m = seconds / 60
        val s = seconds % 60
        return String.format(Locale.US, "%d:%02d", m, s)
    }

    private fun formatWithCaption(label: String, caption: String?): String {
        val clean = caption.orEmpty().replace('\n', ' ').trim()
        return if (clean.isEmpty()) label else "$label: $clean"
    }
}
