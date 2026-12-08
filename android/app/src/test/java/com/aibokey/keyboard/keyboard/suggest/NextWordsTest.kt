package com.aibokey.keyboard.keyboard.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextWordsTest {

    @Test
    fun `predicts habits, most frequent first, ignoring one-offs`() {
        val m = NextWords()
        repeat(3) { m.note("good", "morning") }
        repeat(2) { m.note("good", "night") }
        m.note("good", "grief")
        assertEquals(listOf("morning", "night"), m.predict("good", 3))
        assertEquals(listOf("morning"), m.predict("Good", 1))
        assertTrue(m.predict("bad", 3).isEmpty())
    }

    @Test
    fun `matching ignores case`() {
        val m = NextWords()
        m.note("The", "Office")
        assertEquals(1, m.count("the", "office"))
        assertEquals(1, m.count("THE", "Office"))
    }

    @Test
    fun `sinhala pairs`() {
        val m = NextWords()
        repeat(2) { m.note("ලොකු", "වැඩ") }
        assertEquals(listOf("වැඩ"), m.predict("ලොකු", 3))
    }

    @Test
    fun `decay forgets rare pairs when full and keeps habits`() {
        val m = NextWords(maxPairs = 3)
        repeat(8) { m.note("a", "habit") }
        m.note("b", "once")
        m.note("c", "once")
        m.note("d", "once")
        assertEquals(4, m.count("a", "habit"))
        assertEquals(0, m.count("b", "once"))
    }

    @Test
    fun `round trip`() {
        val m = NextWords()
        repeat(2) { m.note("see", "you") }
        m.note("ලොකු", "වැඩ")
        val copy = NextWords.parse(m.serialize())
        assertEquals(2, copy.count("see", "you"))
        assertEquals(1, copy.count("ලොකු", "වැඩ"))
        assertTrue(NextWords.parse("junk\nline\twithout\tnumber\n").predict("line", 3).isEmpty())
    }

    @Test
    fun `previous word needs a finished word and a space`() {
        assertEquals("good", NextWords.previousWord("very good "))
        assertEquals("ලොකු", NextWords.previousWord("මට ලොකු "))
        assertEquals("don't", NextWords.previousWord("I don't "))
        assertNull("still typing", NextWords.previousWord("very good"))
        assertNull("new sentence", NextWords.previousWord("Thanks. "))
        assertNull("not a word", NextWords.previousWord("call 123 "))
        assertNull(NextWords.previousWord(""))
    }
}
