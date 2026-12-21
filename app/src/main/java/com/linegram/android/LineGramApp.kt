package com.linegram.android

import android.app.Application
import com.linegram.android.core.ayu.AyuSettingsStore
import com.linegram.android.core.ayu.LocalMessageHistoryStore
import com.linegram.android.core.cache.BitmapLruCache
import com.linegram.android.core.config.ApiCredentialsStore
import com.linegram.android.core.lazy.LazyModules
import com.linegram.android.core.media.MediaPipeline
import com.linegram.android.core.tdlib.LineTdEngine
import com.linegram.android.data.repository.TelegramRepository
import com.linegram.android.nativeaccel.NativeAccel

class AppContainer(app: Application) {
    val credentialsStore = ApiCredentialsStore(app)
    val ayuSettingsStore = AyuSettingsStore(app)
    val localHistoryStore = LocalMessageHistoryStore(app)
    val bitmapCache = BitmapLruCache()
    val tdEngine = LineTdEngine(app)
    val mediaPipeline = MediaPipeline(tdEngine, bitmapCache, credentialsStore)
    val lazyModules = LazyModules(app)
    val repository = TelegramRepository(tdEngine, mediaPipeline, ayuSettingsStore, localHistoryStore)

    init {
        NativeAccel.isNativeLoaded
        tdEngine.setOnlineOption(!ayuSettingsStore.settings.value.effectiveDontSendOnline)
    }
}

class LineGramApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        container.bitmapCache.trim(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            container.lazyModules.releaseAll()
        }
    }
}
