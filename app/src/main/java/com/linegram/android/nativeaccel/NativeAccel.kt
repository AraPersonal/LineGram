package com.linegram.android.nativeaccel

/**
 * Zero-overhead JNI bridge to the C++20 ARM32/ARM64 NEON + LTO native accelerator.
 * Includes pure-Kotlin fallbacks so JVM unit tests run without loading Android .so binaries.
 */
object NativeAccel {
    val isNativeLoaded: Boolean = try {
        System.loadLibrary("line_accel")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    } catch (_: SecurityException) {
        false
    }

    @JvmStatic
    private external fun nativeFastBoxBlurArgb(
        pixels: IntArray,
        width: Int,
        height: Int,
        radius: Int
    )

    @JvmStatic
    private external fun nativeComputeAccentIndex(chatId: Long, paletteSize: Int): Int

    @JvmStatic
    private external fun nativeGetRuntimeInfo(): String

    fun fastBoxBlur(pixels: IntArray, width: Int, height: Int, radius: Int = 3) {
        if (pixels.isEmpty() || width <= 0 || height <= 0 || radius <= 0) return
        if (isNativeLoaded) {
            nativeFastBoxBlurArgb(pixels, width, height, radius)
        } else {
            kotlinBoxBlurFallback(pixels, width, height, radius.coerceAtMost(12))
        }
    }

    fun accentIndex(chatId: Long, paletteSize: Int): Int {
        if (paletteSize <= 0) return 0
        return if (isNativeLoaded) {
            nativeComputeAccentIndex(chatId, paletteSize)
        } else {
            var x = chatId.toULong() + 0x9e3779b97f4a7c15uL
            x = (x xor (x shr 30)) * 0xbf58476d1ce4e5b9uL
            x = (x xor (x shr 27)) * 0x94d049bb133111ebuL
            x = x xor (x shr 31)
            (x % paletteSize.toULong()).toInt()
        }
    }

    fun runtimeInfo(): String {
        return if (isNativeLoaded) {
            nativeGetRuntimeInfo()
        } else {
            "ABI: JVM Fallback | Scalar | Cores: ${Runtime.getRuntime().availableProcessors()}"
        }
    }

    private fun kotlinBoxBlurFallback(pixels: IntArray, width: Int, height: Int, radius: Int) {
        val temp = IntArray(pixels.size)
        val div = radius * 2 + 1
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                var a = 0; var r = 0; var g = 0; var b = 0
                for (k in -radius..radius) {
                    val px = pixels[row + (x + k).coerceIn(0, width - 1)]
                    a += (px ushr 24) and 0xFF
                    r += (px ushr 16) and 0xFF
                    g += (px ushr 8) and 0xFF
                    b += px and 0xFF
                }
                temp[row + x] = ((a / div) shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            }
        }
        for (x in 0 until width) {
            for (y in 0 until height) {
                var a = 0; var r = 0; var g = 0; var b = 0
                for (k in -radius..radius) {
                    val px = temp[(y + k).coerceIn(0, height - 1) * width + x]
                    a += (px ushr 24) and 0xFF
                    r += (px ushr 16) and 0xFF
                    g += (px ushr 8) and 0xFF
                    b += px and 0xFF
                }
                pixels[y * width + x] = ((a / div) shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            }
        }
    }
}
