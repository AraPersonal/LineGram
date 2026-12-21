package com.linegram.android.core.lazy

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

/**
 * Heavy optional modules are kept unallocated until the user explicitly opens them.
 * This keeps cold-start time minimal and idle RAM footprint tiny without removing features.
 */
class LazyModules(private val context: Context) {
    @Volatile
    private var webAppLauncher: WebAppLauncherModule? = null

    @Volatile
    private var callEngineStub: CallEngineModule? = null

    @Volatile
    private var mediaEditorStub: MediaEditorModule? = null

    fun openExternalOrMiniApp(url: String) {
        val launcher = webAppLauncher ?: synchronized(this) {
            webAppLauncher ?: WebAppLauncherModule(context).also { webAppLauncher = it }
        }
        launcher.launch(url)
    }

    fun loadedModuleNames(): List<String> = buildList {
        if (webAppLauncher != null) add("MiniApp Browser")
        if (callEngineStub != null) add("WebRTC Calls")
        if (mediaEditorStub != null) add("Media Editor")
    }

    fun releaseAll() {
        webAppLauncher = null
        callEngineStub = null
        mediaEditorStub = null
    }
}

class WebAppLauncherModule(private val context: Context) {
    fun launch(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Log.w("LineGram", "Failed to open URL: $url", it)
        }
    }
}

class CallEngineModule
class MediaEditorModule
