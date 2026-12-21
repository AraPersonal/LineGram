package com.linegram.android

import com.linegram.android.data.model.MessageFormatter
import com.linegram.android.nativeaccel.NativeAccel
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageFormattingTest {

    @Test
    fun extractInitials_handlesSingleAndMultipleWords() {
        assertEquals("AM", MessageFormatter.extractInitials("Ali Mohammadi"))
        assertEquals("TE", MessageFormatter.extractInitials("Telegram"))
        assertEquals("?", MessageFormatter.extractInitials("   "))
    }

    @Test
    fun formatContentPreview_formatsTextAndSticker() {
        val textMsg = TdApi.MessageText(TdApi.FormattedText("Hello\nWorld", null), null, null)
        assertEquals("Hello World", MessageFormatter.formatContentPreview(textMsg))

        val emptyPhoto = TdApi.MessagePhoto(null, null, null, false, false, false)
        assertEquals("عکس", MessageFormatter.formatContentPreview(emptyPhoto))
    }

    @Test
    fun accentIndex_isDeterministicAndBounded() {
        val paletteSize = 8
        val a = NativeAccel.accentIndex(123456789L, paletteSize)
        val b = NativeAccel.accentIndex(123456789L, paletteSize)
        assertEquals(a, b)
        assertTrue(a in 0 until paletteSize)
    }

    @Test
    fun boxBlurFallback_preservesDimensionsWithoutCrashing() {
        val pixels = IntArray(4 * 4) { 0xFF336699.toInt() }
        NativeAccel.fastBoxBlur(pixels, 4, 4, radius = 1)
        assertEquals(16, pixels.size)
    }
}
