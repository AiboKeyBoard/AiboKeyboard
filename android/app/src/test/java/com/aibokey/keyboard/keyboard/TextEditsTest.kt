package com.aibokey.keyboard.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class TextEditsTest {

    private fun deleted(text: String, words: Int) = text.substring(TextEdits.wordStart(text, words))

    @Test
    fun `backspace slide selects whole words from the end`() {
        assertEquals("world", deleted("hello world", 1))
        assertEquals("hello world", deleted("hello world", 2))
        assertEquals("world  ", deleted("hello world  ", 1))
        assertEquals("", deleted("hello", 0))
    }

    @Test
    fun `punctuation stays with its word and sinhala words count as words`() {
        assertEquals("you?", deleted("how are you?", 1))
        assertEquals("ගෙදර යනවා", deleted("මම ගෙදර යනවා", 2))
    }

    @Test
    fun `never goes past the start`() {
        assertEquals("one two", deleted("one two", 5))
        assertEquals("", deleted("", 3))
    }
}
