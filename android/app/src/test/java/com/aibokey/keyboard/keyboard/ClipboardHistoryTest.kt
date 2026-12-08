package com.aibokey.keyboard.keyboard

import com.aibokey.keyboard.keyboard.ClipboardHistory.Companion.MAX_RECENT
import com.aibokey.keyboard.keyboard.ClipboardHistory.Companion.RECENT_TTL_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardHistoryTest {

    private val t0 = 1_700_000_000_000L

    private fun ClipboardHistory.recentTexts(now: Long = t0) = recent(now).map { it.text }

    @Test
    fun `copies are listed newest first and a repeated copy moves to the top`() {
        val h = ClipboardHistory()
        h.add("first", t0)
        h.add("second", t0 + 1)
        h.add("first", t0 + 2)
        assertEquals(listOf("first", "second"), h.recentTexts(t0 + 3))
    }

    @Test
    fun `recent copies expire after an hour, pinned ones stay`() {
        val h = ClipboardHistory()
        h.add("keep me", t0)
        h.add("forget me", t0)
        h.setPinned("keep me", true, t0)
        val later = t0 + RECENT_TTL_MS + 1
        assertTrue(h.recent(later).isEmpty())
        assertEquals(listOf("keep me"), h.pinned().map { it.text })
    }

    @Test
    fun `only the newest recent copies are kept`() {
        val h = ClipboardHistory()
        repeat(MAX_RECENT + 5) { h.add("copy $it", t0 + it) }
        val texts = h.recentTexts(t0 + 100)
        assertEquals(MAX_RECENT, texts.size)
        assertEquals("copy ${MAX_RECENT + 4}", texts.first())
    }

    @Test
    fun `sensitive copies, codes and passwords are never kept`() {
        val h = ClipboardHistory()
        assertFalse(h.add("hunter2secret", t0, sensitive = true))
        assertFalse(h.add("482913", t0))
        assertFalse(h.add("Tr0ub4dor&3", t0))
        assertFalse(h.add("   ", t0))
        assertTrue(h.recentTexts().isEmpty())
    }

    @Test
    fun `messages, links, emails and phone numbers are kept`() {
        val h = ClipboardHistory()
        assertTrue(h.add("machan heta enawada?", t0))
        assertTrue(h.add("https://example.com/page?id=42", t0))
        assertTrue(h.add("someone@example.com", t0))
        assertTrue(h.add("+94 77 123 4567", t0))
        assertTrue(h.add("කොහොමද", t0))
        assertEquals(5, h.recentTexts().size)
    }

    @Test
    fun `the same system clip is recorded once, so a deleted copy does not come back`() {
        val h = ClipboardHistory()
        assertTrue(h.add("hello there", t0, clipKey = "1:abc"))
        h.remove("hello there")
        assertFalse(h.add("hello there", t0 + 10, clipKey = "1:abc"))
        assertTrue(h.recentTexts().isEmpty())
        assertTrue("a new copy of the same text is recorded", h.add("hello there", t0 + 20, clipKey = "2:abc"))
    }

    @Test
    fun `clear recent keeps pins, clear all removes everything`() {
        val h = ClipboardHistory()
        h.add("a message", t0)
        h.add("an address", t0)
        h.setPinned("an address", true, t0)
        h.clearRecent()
        assertTrue(h.recentTexts().isEmpty())
        assertEquals(1, h.pinned().size)
        h.clearAll()
        assertTrue(h.isEmpty(t0))
    }

    @Test
    fun `unpinning makes a copy recent again`() {
        val h = ClipboardHistory()
        h.add("note", t0)
        h.setPinned("note", true, t0)
        h.setPinned("note", false, t0 + 5)
        assertEquals(listOf("note"), h.recentTexts(t0 + 6))
        assertTrue(h.pinned().isEmpty())
    }

    @Test
    fun `history survives saving and loading, including tabs, newlines and backslashes`() {
        val h = ClipboardHistory()
        h.add("line one\nline two\twith a tab and a \\ backslash", t0, clipKey = "7:x")
        h.add("pinned text", t0 + 1)
        h.setPinned("pinned text", true, t0 + 1)
        assertTrue(h.isDirty)
        val saved = h.serialize()
        assertFalse(h.isDirty)

        val loaded = ClipboardHistory.parse(saved)
        assertEquals(h.recentTexts(t0 + 2), loaded.recentTexts(t0 + 2))
        assertEquals(h.pinned(), loaded.pinned())
        assertFalse("the last clip key is kept", loaded.add("anything", t0 + 3, clipKey = "7:x"))
    }

    @Test
    fun `a damaged file loads what it can`() {
        val loaded = ClipboardHistory.parse("garbage\n$t0\t0\tgood line\nnot-a-time\t0\tbad\n")
        assertEquals(listOf("good line"), loaded.recentTexts(t0 + 1))
    }
}
