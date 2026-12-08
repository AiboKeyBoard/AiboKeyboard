package com.aibokey.keyboard.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenSegmentBuilderTest {

    private fun block(text: String, left: Int, top: Int, right: Int = left + 100, bottom: Int = top + 40) =
        OcrBlock(text, left, top, right, bottom)

    @Test
    fun `blocks are ordered top to bottom then left to right within a row`() {
        val result = ScreenSegmentBuilder.build(
            listOf(
                block("third", left = 10, top = 300),
                block("second", left = 400, top = 105),
                block("first", left = 10, top = 100),
            ),
        )
        assertEquals(listOf("first", "second", "third"), result.segments.map { it.text })
        assertEquals(listOf("s0", "s1", "s2"), result.segments.map { it.id })
        assertEquals(0, result.droppedForLimits)
    }

    @Test
    fun `chat bubbles at different heights stay in vertical order`() {
        val result = ScreenSegmentBuilder.build(
            listOf(
                block("reply", left = 600, top = 220, bottom = 280),
                block("hello", left = 20, top = 100, bottom = 160),
            ),
        )
        assertEquals(listOf("hello", "reply"), result.segments.map { it.text })
    }

    @Test
    fun `status bar and letterless blocks are dropped`() {
        val result = ScreenSegmentBuilder.build(
            listOf(
                block("Carrier", left = 10, top = 0, bottom = 50),
                block("12:45", left = 300, top = 200),
                block("•••  99+", left = 10, top = 260),
                block("ආයුබෝවන්", left = 10, top = 320),
            ),
            ignoreAboveY = 60,
        )
        assertEquals(listOf("ආයුබෝවන්"), result.segments.map { it.text })
        assertEquals(0, result.droppedForLimits)
    }

    @Test
    fun `lines are trimmed and blank lines removed`() {
        val result = ScreenSegmentBuilder.build(listOf(block("  Hello \n\n   world  \n", left = 0, top = 100)))
        assertEquals("Hello\nworld", result.segments.single().text)
    }

    @Test
    fun `segment count limit drops the rest and reports them`() {
        val blocks = (0 until 5).map { block("line $it", left = 0, top = 100 + it * 100) }
        val result = ScreenSegmentBuilder.build(blocks, maxSegments = 3)
        assertEquals(listOf("line 0", "line 1", "line 2"), result.segments.map { it.text })
        assertEquals(2, result.droppedForLimits)
    }

    @Test
    fun `total character limit skips blocks that would exceed it`() {
        val blocks = listOf(
            block("a".repeat(6), left = 0, top = 100),
            block("b".repeat(6), left = 0, top = 200),
            block("c".repeat(3), left = 0, top = 300),
        )
        val result = ScreenSegmentBuilder.build(blocks, maxTotalChars = 10)
        assertEquals(listOf("aaaaaa", "ccc"), result.segments.map { it.text })
        assertEquals(1, result.droppedForLimits)
    }

    @Test
    fun `long blocks are truncated and flagged`() {
        val result = ScreenSegmentBuilder.build(listOf(block("x".repeat(20), left = 0, top = 100)), maxSegmentChars = 8)
        val segment = result.segments.single()
        assertEquals("x".repeat(8), segment.text)
        assertTrue(segment.truncated)
    }

    @Test
    fun `truncation never splits a surrogate pair`() {
        val text = "abc" + "\uD83D\uDE00" + "def" // emoji occupies indices 3 and 4
        val segment = ScreenSegmentBuilder.build(listOf(block(text, left = 0, top = 100)), maxSegmentChars = 4)
            .segments.single()
        assertEquals("abc", segment.text)
        assertFalse(Character.isHighSurrogate(segment.text.last()))
    }

    @Test
    fun `short blocks are not flagged as truncated`() {
        val segment = ScreenSegmentBuilder.build(listOf(block("hi", left = 0, top = 100))).segments.single()
        assertFalse(segment.truncated)
    }

    @Test
    fun `empty input yields no segments`() {
        val result = ScreenSegmentBuilder.build(emptyList())
        assertTrue(result.segments.isEmpty())
        assertEquals(0, result.droppedForLimits)
    }
}
