package com.linegram.android.core.config

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.linegram.android.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TelegramCredentials(
    val apiId: Int,
    val apiHash: String
) {
    val isValid: Boolean get() = apiId > 0 && apiHash.isNotBlank() && apiHash.length >= 16
}

data class PerfSettings(
    val lowRamRgb565Mode: Boolean,
    val pauseOffscreenAnimations: Boolean,
    val autoDownloadThumbnails: Boolean
)

/**
 * Stores Telegram API credentials (preferring BuildConfig injected from local.properties / CI secrets)
 * and adaptive ARM32/ARM64 performance preferences.
 */
class ApiCredentialsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val defaultLowRam: Boolean = detectLowRamDevice(context)

    private val _credentials = MutableStateFlow(loadCredentials())
    val credentials: StateFlow<TelegramCredentials> = _credentials.asStateFlow()

    private val _perfSettings = MutableStateFlow(loadPerfSettings())
    val perfSettings: StateFlow<PerfSettings> = _perfSettings.asStateFlow()

    val is32BitOnlyDevice: Boolean = Build.SUPPORTED_64_BIT_ABIS.isEmpty()

    private fun loadCredentials(): TelegramCredentials {
        val storedId = prefs.getInt(KEY_API_ID, 0)
        val storedHash = prefs.getString(KEY_API_HASH, "").orEmpty()
        if (storedId > 0 && storedHash.isNotBlank()) {
            return TelegramCredentials(storedId, storedHash)
        }
        return TelegramCredentials(BuildConfig.TELEGRAM_API_ID, BuildConfig.TELEGRAM_API_HASH)
    }

    fun saveCredentials(apiId: Int, apiHash: String) {
        val cleanHash = apiHash.trim()
        prefs.edit()
            .putInt(KEY_API_ID, apiId)
            .putString(KEY_API_HASH, cleanHash)
            .apply()
        _credentials.value = TelegramCredentials(apiId, cleanHash)
    }

    fun clearCredentials() {
        prefs.edit().remove(KEY_API_ID).remove(KEY_API_HASH).apply()
        _credentials.value = TelegramCredentials(
            BuildConfig.TELEGRAM_API_ID,
            BuildConfig.TELEGRAM_API_HASH
        )
    }

    private fun loadPerfSettings(): PerfSettings = PerfSettings(
        lowRamRgb565Mode = prefs.getBoolean(KEY_LOW_RAM_MODE, defaultLowRam),
        pauseOffscreenAnimations = prefs.getBoolean(KEY_PAUSE_OFFSCREEN, true),
        autoDownloadThumbnails = prefs.getBoolean(KEY_AUTO_THUMBS, true)
    )

    fun setLowRamRgb565Mode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOW_RAM_MODE, enabled).apply()
        _perfSettings.value = _perfSettings.value.copy(lowRamRgb565Mode = enabled)
    }

    fun setPauseOffscreenAnimations(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PAUSE_OFFSCREEN, enabled).apply()
        _perfSettings.value = _perfSettings.value.copy(pauseOffscreenAnimations = enabled)
    }

    fun setAutoDownloadThumbnails(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_THUMBS, enabled).apply()
        _perfSettings.value = _perfSettings.value.copy(autoDownloadThumbnails = enabled)
    }

    private fun detectLowRamDevice(context: Context): Boolean {
        if (Build.SUPPORTED_64_BIT_ABIS.isEmpty()) return true
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return false
        if (am.isLowRamDevice) return true
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val totalRamGb = info.totalMem / (1024.0 * 1024.0 * 1024.0)
        return totalRamGb < 3.5
    }

    companion object {
        private const val PREFS_NAME = "linegram_prefs"
        private const val KEY_API_ID = "api_id"
        private const val KEY_API_HASH = "api_hash"
        private const val KEY_LOW_RAM_MODE = "low_ram_rgb565"
        private const val KEY_PAUSE_OFFSCREEN = "pause_offscreen_anim"
        private const val KEY_AUTO_THUMBS = "auto_download_thumbs"
    }
}
