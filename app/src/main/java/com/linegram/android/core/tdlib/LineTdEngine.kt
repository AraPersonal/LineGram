package com.linegram.android.core.tdlib

import android.content.Context
import android.os.Build
import com.linegram.android.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

class TdException(val code: Int, override val message: String) : Exception("TDLib($code): $message")

/**
 * Lightweight, zero-overhead Kotlin Coroutines wrapper over TDLib 1.8.72 JNI bindings.
 */
class LineTdEngine(context: Context) {
    private val filesRoot = File(context.filesDir, "tdlib").apply { mkdirs() }
    private val mediaRoot = File(filesRoot, "files").apply { mkdirs() }

    private val _updates = MutableSharedFlow<TdApi.Update>(
        extraBufferCapacity = Channel.UNLIMITED
    )
    val updates: SharedFlow<TdApi.Update> = _updates.asSharedFlow()

    private val _authState = MutableStateFlow<TdApi.AuthorizationState?>(null)
    val authState: StateFlow<TdApi.AuthorizationState?> = _authState.asStateFlow()

    private val _connectionState = MutableStateFlow<TdApi.ConnectionState?>(null)
    val connectionState: StateFlow<TdApi.ConnectionState?> = _connectionState.asStateFlow()

    private val _engineError = MutableStateFlow<String?>(null)
    val engineError: StateFlow<String?> = _engineError.asStateFlow()

    @Volatile
    private var nativeClient: Client? = null

    @Volatile
    private var activeApiId: Int = 0

    @Volatile
    private var activeApiHash: String = ""

    private val started = AtomicBoolean(false)
    private val paramsSent = AtomicBoolean(false)

    val isNativeLoaded: Boolean = try {
        System.loadLibrary("tdjni")
        true
    } catch (_: Throwable) {
        false
    }

    @Synchronized
    fun start(apiId: Int, apiHash: String) {
        if (!isNativeLoaded) {
            _engineError.value = "کتابخانه بومی libtdjni.so بارگذاری نشد."
            return
        }
        if (apiId <= 0 || apiHash.isBlank()) return
        if (started.get() && activeApiId == apiId && activeApiHash == apiHash) return

        activeApiId = apiId
        activeApiHash = apiHash
        _engineError.value = null
        paramsSent.set(false)

        if (nativeClient != null) {
            try {
                nativeClient?.send(TdApi.Close(), null)
            } catch (_: Throwable) {
            }
            nativeClient = null
        }

        try {
            Client.execute(TdApi.SetLogVerbosityLevel(1))
        } catch (_: Throwable) {
        }

        started.set(true)
        nativeClient = Client.create(
            { obj ->
                if (obj is TdApi.Update) {
                    handleCoreUpdate(obj)
                    _updates.tryEmit(obj)
                }
            },
            { err ->
                _engineError.value = err?.message ?: "خطای داخلی TDLib"
            },
            { err ->
                _engineError.value = err?.message ?: "خطای پیش‌بینی‌نشده TDLib"
            }
        )
    }

    private fun handleCoreUpdate(update: TdApi.Update) {
        when (update) {
            is TdApi.UpdateAuthorizationState -> {
                val state = update.authorizationState
                _authState.value = state
                when (state) {
                    is TdApi.AuthorizationStateWaitTdlibParameters -> {
                        if (paramsSent.compareAndSet(false, true)) {
                            sendTdlibParameters()
                        }
                    }
                    is TdApi.AuthorizationStateReady -> {
                        applyPerformanceOptions()
                    }
                    is TdApi.AuthorizationStateClosed -> {
                        paramsSent.set(false)
                        started.set(false)
                        nativeClient = null
                        if (activeApiId > 0 && activeApiHash.isNotBlank()) {
                            start(activeApiId, activeApiHash)
                        }
                    }
                    else -> Unit
                }
            }
            is TdApi.UpdateConnectionState -> {
                _connectionState.value = update.state
            }
            else -> Unit
        }
    }

    private fun sendTdlibParameters() {
        val params = TdApi.SetTdlibParameters(
            /* useTestDc = */ false,
            /* databaseDirectory = */ filesRoot.absolutePath,
            /* filesDirectory = */ mediaRoot.absolutePath,
            /* databaseEncryptionKey = */ ByteArray(0),
            /* useFileDatabase = */ true,
            /* useChatInfoDatabase = */ true,
            /* useMessageDatabase = */ true,
            /* useSecretChats = */ true,
            /* apiId = */ activeApiId,
            /* apiHash = */ activeApiHash,
            /* systemLanguageCode = */ Locale.getDefault().language.ifBlank { "en" },
            /* deviceModel = */ "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            /* systemVersion = */ "Android ${Build.VERSION.RELEASE}",
            /* applicationVersion = */ BuildConfig.VERSION_NAME
        )
        nativeClient?.send(params) { res ->
            if (res is TdApi.Error) {
                paramsSent.set(false)
                _engineError.value = "خطا در راه‌اندازی TDLib: ${res.message}"
            }
        }
    }

    private fun applyPerformanceOptions() {
        val client = nativeClient ?: return
        client.send(TdApi.SetOption("use_storage_optimizer", TdApi.OptionValueBoolean(true)), null)
        client.send(TdApi.SetOption("online", TdApi.OptionValueBoolean(onlinePreferred)), null)
        client.send(TdApi.SetOption("ignore_inline_thumbnails", TdApi.OptionValueBoolean(false)), null)
    }

    @Volatile
    private var onlinePreferred: Boolean = true

    fun setOnlineOption(isOnline: Boolean) {
        onlinePreferred = isOnline
        nativeClient?.send(TdApi.SetOption("online", TdApi.OptionValueBoolean(isOnline)), null)
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun <T : TdApi.Object> send(function: TdApi.Function<T>): T {
        val client = nativeClient
            ?: throw TdException(-1, "موتور TDLib هنوز راه‌اندازی نشده است.")
        val deferred = CompletableDeferred<TdApi.Object>()
        try {
            client.send(function) { result ->
                if (!deferred.isCompleted) {
                    if (result is TdApi.Error) {
                        deferred.completeExceptionally(TdException(result.code, result.message))
                    } else {
                        deferred.complete(result)
                    }
                }
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            throw TdException(-2, t.message ?: "خطا در ارسال درخواست به TDLib")
        }
        return deferred.await() as T
    }

    fun restartWithCredentials(apiId: Int, apiHash: String) {
        activeApiId = apiId
        activeApiHash = apiHash
        started.set(false)
        paramsSent.set(false)
        start(apiId, apiHash)
    }

    fun clearError() {
        _engineError.value = null
    }

    fun logOut() {
        nativeClient?.send(TdApi.LogOut(), null)
    }
}
