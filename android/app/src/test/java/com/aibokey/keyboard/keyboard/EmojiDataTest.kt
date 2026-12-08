package com.aibokey.keyboard.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiDataTest {

    private val all = EmojiData.categories.flatMap { it.emoji }

    @Test
    fun `every category has emoji and a distinct tab`() {
        assertEquals(8, EmojiData.categories.size)
        for (category in EmojiData.categories) {
            assertTrue(category.emoji.size >= 20)
            assertTrue(category.icon.isNotBlank())
        }
        assertEquals(EmojiData.categories.size, EmojiData.categories.map { it.icon }.toSet().size)
        assertEquals(EmojiData.categories.size, EmojiData.categories.map { it.nameRes }.toSet().size)
    }

    @Test
    fun `no emoji is listed twice`() {
        val repeated = all.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        assertTrue("listed more than once: $repeated", repeated.isEmpty())
    }

    @Test
    fun `no entry contains plain text`() {
        for (emoji in all) {
            assertTrue("'$emoji'", emoji.isNotEmpty() && emoji.none { it.isLetterOrDigit() || it.isWhitespace() })
        }
    }

    @Test
    fun `one backspace removes exactly what one tap typed`() {
        for (emoji in all) {
            val text = "ab$emoji"
            assertEquals("for '$emoji'", "ab", text.dropLast(BackspaceUnit.length(text)))
        }
    }
}
