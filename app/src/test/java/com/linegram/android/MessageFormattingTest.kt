package com.linegram.android

import com.linegram.android.core.ayu.AyuSettings
import com.linegram.android.data.model.MessageFormatter
import com.linegram.android.nativeaccel.NativeAccel
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun formatContentPreview_formatsTextAndPhoto() {
        val textMsg = TdApi.MessageText(TdApi.FormattedText("Hello\nWorld", null), null, null)
        assertEquals("Hello World", MessageFormatter.formatContentPreview(textMsg))

        val emptyPhoto = TdApi.MessagePhoto(null, null, null, false, false, false)
        assertEquals("عکس", MessageFormatter.formatContentPreview(emptyPhoto))
    }

    @Test
    fun formatMessageTime_respectsShowSecondsFlag() {
        val withoutSec = MessageFormatter.formatMessageTime(1_700_000_000, showSeconds = false)
        val withSec = MessageFormatter.formatMessageTime(1_700_000_000, showSeconds = true)
        assertEquals(5, withoutSec.length) // HH:mm
        assertEquals(8, withSec.length) // HH:mm:ss
    }

    @Test
    fun formatDateGroupHeader_returnsTodayAndYesterday() {
        val nowMs = 1_700_000_000_000L
        val nowSec = (nowMs / 1000L).toInt()
        assertEquals("امروز", MessageFormatter.formatDateGroupHeader(nowSec, nowMs))
        assertEquals("دیروز", MessageFormatter.formatDateGroupHeader(nowSec - 86_400, nowMs))
    }

    @Test
    fun formatFileSizeAndDuration_formatsHumanReadable() {
        assertEquals("512 B", MessageFormatter.formatFileSize(512))
        assertEquals("2 KB", MessageFormatter.formatFileSize(2048))
        assertEquals("1.5 MB", MessageFormatter.formatFileSize(1_572_864))
        assertEquals("2:05", MessageFormatter.formatDuration(125))
    }

    @Test
    fun ayuSettings_effectiveGhostFlagsFollowMasterToggle() {
        val off = AyuSettings(ghostModeEnabled = false, dontReadMessages = true, dontSendOnline = true, dontSendTyping = true)
        assertFalse(off.effectiveDontRead)
        assertFalse(off.effectiveDontSendOnline)
        assertFalse(off.effectiveDontSendTyping)

        val on = off.copy(ghostModeEnabled = true, dontSendTyping = false)
        assertTrue(on.effectiveDontRead)
        assertTrue(on.effectiveDontSendOnline)
        assertFalse(on.effectiveDontSendTyping)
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
