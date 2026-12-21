package com.linegram.android.core.threading

import android.os.Process
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Priority-isolated thread pools keeping the UI/Render thread completely free during 120Hz scrolling.
 */
object LineDispatchers {
    private val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)

    // Display-priority workers for thumbnail decoding, NEON blur, and text pre-formatting.
    val frameCritical: CoroutineDispatcher = Executors.newFixedThreadPool(
        (cores / 2).coerceIn(2, 4)
    ) { runnable ->
        val idx = frameCounter.incrementAndGet()
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY)
            runnable.run()
        }, "line-frame-$idx").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    // Dedicated bounded I/O dispatcher for TDLib IPC calls.
    val tdEngine: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(4)

    // Low-priority background pool for prefetching and storage optimization.
    val backgroundIo: CoroutineDispatcher = Executors.newFixedThreadPool(2) { runnable ->
        val idx = bgCounter.incrementAndGet()
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            runnable.run()
        }, "line-bg-$idx").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    val main: CoroutineDispatcher = Dispatchers.Main.immediate

    private val frameCounter = AtomicInteger(0)
    private val bgCounter = AtomicInteger(0)
}
