package com.aibokey.keyboard.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class BackspaceUnitTest {

    private fun afterBackspace(text: String) = text.dropLast(BackspaceUnit.length(text))

    @Test
    fun `plain text loses one character`() {
        assertEquals("hell", afterBackspace("hello"))
        assertEquals("", afterBackspace("a"))
        assertEquals("", afterBackspace(""))
        assertEquals(0, BackspaceUnit.length(""))
    }

    @Test
    fun `a single code point emoji is removed whole`() {
        assertEquals("hi ", afterBackspace("hi 😀"))
        assertEquals("😀", afterBackspace("😀😂"))
    }

    @Test
    fun `emoji made of several code points are removed whole`() {
        assertEquals("a", afterBackspace("a🇱🇰"))            // flag: two regional indicators
        assertEquals("a", afterBackspace("a❤️"))            // heart + presentation selector
        assertEquals("a", afterBackspace("a👍🏽"))           // thumbs up + skin tone
        assertEquals("a", afterBackspace("a🏳️‍🌈"))          // ZWJ sequence
        assertEquals("a", afterBackspace("a👨‍👩‍👧‍👦"))        // family: four people joined
    }

    @Test
    fun `only the last of several flags is removed`() {
        assertEquals("🇱🇰🇮🇳", afterBackspace("🇱🇰🇮🇳🇯🇵"))
        assertEquals("🇱🇰", afterBackspace("🇱🇰🇮🇳"))
    }

    @Test
    fun `sinhala vowel signs and conjuncts are removed one code point at a time`() {
        assertEquals("ක", afterBackspace("කා"))
        assertEquals("ක්\u200D", afterBackspace("ක්\u200Dර"))
        assertEquals("ක්", afterBackspace("ක්\u200D"))
    }

    @Test
    fun `an emoji after a long text is still found`() {
        val long = "x".repeat(500)
        assertEquals(long, afterBackspace("$long🇱🇰"))
        // A run of flags longer than the look-behind window keeps its pairing.
        val flags = "🇱🇰".repeat(20)
        assertEquals("🇱🇰".repeat(19), afterBackspace(flags))
    }

    @Test
    fun `emojiSequenceLength reports only emoji longer than one code point`() {
        assertEquals(0, BackspaceUnit.emojiSequenceLength(""))
        assertEquals(0, BackspaceUnit.emojiSequenceLength("abc"))
        assertEquals(0, BackspaceUnit.emojiSequenceLength("කා"))
        assertEquals(0, BackspaceUnit.emojiSequenceLength("hi 😀"))
        assertEquals(4, BackspaceUnit.emojiSequenceLength("hi 🇱🇰"))
        assertEquals(2, BackspaceUnit.emojiSequenceLength("hi ❤️"))
    }
}
