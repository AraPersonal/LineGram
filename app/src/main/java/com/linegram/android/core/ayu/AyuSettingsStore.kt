package com.linegram.android.core.ayu

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DoubleTapAction(val label: String) {
    REPLY("پاسخ"),
    REACTION("ری‌اکشن ❤️"),
    COPY("کپی متن"),
    NONE("هیچکدام")
}

enum class ThemeMode(val label: String) {
    DARK("تیره"),
    LIGHT("روشن"),
    SYSTEM("سیستم")
}

@Immutable
data class AyuSettings(
    val ghostModeEnabled: Boolean = false,
    val dontReadMessages: Boolean = true,
    val dontSendOnline: Boolean = true,
    val dontSendTyping: Boolean = true,
    val markReadAfterSend: Boolean = true,
    val saveDeletedMessages: Boolean = true,
    val saveEditHistory: Boolean = true,
    val deletedMarkText: String = "حذف‌شده",
    val showSecondsInTime: Boolean = false,
    val showPeerIds: Boolean = true,
    val doubleTapAction: DoubleTapAction = DoubleTapAction.REPLY,
    val swipeToReplyEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK
) {
    val effectiveDontRead: Boolean get() = ghostModeEnabled && dontReadMessages
    val effectiveDontSendOnline: Boolean get() = ghostModeEnabled && dontSendOnline
    val effectiveDontSendTyping: Boolean get() = ghostModeEnabled && dontSendTyping
}

class AyuSettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AyuSettings> = _settings.asStateFlow()

    private fun load(): AyuSettings {
        val doubleTapName = prefs.getString(KEY_DOUBLE_TAP, DoubleTapAction.REPLY.name).orEmpty()
        val themeName = prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name).orEmpty()
        return AyuSettings(
            ghostModeEnabled = prefs.getBoolean(KEY_GHOST, false),
            dontReadMessages = prefs.getBoolean(KEY_DONT_READ, true),
            dontSendOnline = prefs.getBoolean(KEY_DONT_ONLINE, true),
            dontSendTyping = prefs.getBoolean(KEY_DONT_TYPING, true),
            markReadAfterSend = prefs.getBoolean(KEY_MARK_READ_AFTER_SEND, true),
            saveDeletedMessages = prefs.getBoolean(KEY_SAVE_DELETED, true),
            saveEditHistory = prefs.getBoolean(KEY_SAVE_EDITS, true),
            deletedMarkText = prefs.getString(KEY_DELETED_MARK, "حذف‌شده").orEmpty().ifBlank { "حذف‌شده" },
            showSecondsInTime = prefs.getBoolean(KEY_SHOW_SECONDS, false),
            showPeerIds = prefs.getBoolean(KEY_SHOW_PEER_IDS, true),
            doubleTapAction = runCatching { DoubleTapAction.valueOf(doubleTapName) }
                .getOrDefault(DoubleTapAction.REPLY),
            swipeToReplyEnabled = prefs.getBoolean(KEY_SWIPE_REPLY, true),
            themeMode = runCatching { ThemeMode.valueOf(themeName) }
                .getOrDefault(ThemeMode.DARK)
        )
    }

    fun update(transform: (AyuSettings) -> AyuSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putBoolean(KEY_GHOST, next.ghostModeEnabled)
            .putBoolean(KEY_DONT_READ, next.dontReadMessages)
            .putBoolean(KEY_DONT_ONLINE, next.dontSendOnline)
            .putBoolean(KEY_DONT_TYPING, next.dontSendTyping)
            .putBoolean(KEY_MARK_READ_AFTER_SEND, next.markReadAfterSend)
            .putBoolean(KEY_SAVE_DELETED, next.saveDeletedMessages)
            .putBoolean(KEY_SAVE_EDITS, next.saveEditHistory)
            .putString(KEY_DELETED_MARK, next.deletedMarkText.ifBlank { "حذف‌شده" })
            .putBoolean(KEY_SHOW_SECONDS, next.showSecondsInTime)
            .putBoolean(KEY_SHOW_PEER_IDS, next.showPeerIds)
            .putString(KEY_DOUBLE_TAP, next.doubleTapAction.name)
            .putBoolean(KEY_SWIPE_REPLY, next.swipeToReplyEnabled)
            .putString(KEY_THEME_MODE, next.themeMode.name)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "linegram_ayu_prefs"
        private const val KEY_GHOST = "ghost_mode"
        private const val KEY_DONT_READ = "dont_read"
        private const val KEY_DONT_ONLINE = "dont_online"
        private const val KEY_DONT_TYPING = "dont_typing"
        private const val KEY_MARK_READ_AFTER_SEND = "mark_read_after_send"
        private const val KEY_SAVE_DELETED = "save_deleted"
        private const val KEY_SAVE_EDITS = "save_edits"
        private const val KEY_DELETED_MARK = "deleted_mark"
        private const val KEY_SHOW_SECONDS = "show_seconds"
        private const val KEY_SHOW_PEER_IDS = "show_peer_ids"
        private const val KEY_DOUBLE_TAP = "double_tap_action"
        private const val KEY_SWIPE_REPLY = "swipe_to_reply"
        private const val KEY_THEME_MODE = "theme_mode"
    }
}
