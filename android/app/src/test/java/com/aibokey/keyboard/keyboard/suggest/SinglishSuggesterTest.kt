package com.aibokey.keyboard.keyboard.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SinglishSuggesterTest {

    private val sinhalaWords = WordList.of(
        "ගෙදර" to 8000, "ගෙදරට" to 3000, "කොහොමද" to 9000, "යනවා" to 8000, "යනවාද" to 2000, "වැඩ" to 8000,
        "වැඩක්" to 5000, "හොඳ" to 8000, "එහෙම" to 7000, "මම" to 12000, "the" to 1,
    )
    private val english = EnglishSpeller(
        WordList.of("the" to 22_000_000, "years" to 300_000, "schema" to 2000, "meeting" to 97_000, "mama" to 55_000),
    )
    private val sinhala = SinhalaSuggester(sinhalaWords, english = english)
    private val singlish = SinglishSuggester(sinhalaWords, sinhala, english)

    private fun texts(s: Suggestions) = s.candidates.map { it.text }

    @Test
    fun `the sinhala dictionary becomes singlish words`() {
        val words = SinglishSuggester.romanize(sinhalaWords).words.toSet()
        assertTrue(words.toString(), words.containsAll(listOf("gedara", "kohomada", "yanawa", "wada", "honda", "hoda")))
    }

    @Test
    fun `completes singlish and offers the sinhala script last`() {
        val s = singlish.suggest("geda")
        assertEquals("geda", s.candidates.first().text)
        assertTrue(texts(s).toString(), "gedara" in texts(s))
        assertTrue(singlish.suggest("gedara").typedIsKnown)
        assertEquals("ගෙදර", singlish.suggest("gedara").candidates.last().text)
    }

    @Test
    fun `never autocorrects singlish`() {
        assertNull(singlish.suggest("gedra").autoCorrection)
        assertNull(singlish.suggest("kohomadha").autoCorrection)
    }

    @Test
    fun `another spelling of the same word is not offered`() {
        assertFalse(texts(singlish.suggest("kohomada")).toString(), "kohomadha" in texts(singlish.suggest("kohomada")))
    }

    @Test
    fun `english words typed in singlish get english suggestions`() {
        val s = singlish.suggest("meeting")
        assertEquals(listOf("meeting"), texts(s).take(1))
        assertFalse(texts(s).any(SinglishSuggester::isSinhala))
    }

    @Test
    fun `learned spellings count as singlish`() {
        val user = UserDictionary().apply { notePicked("kohmd") }
        val learned = SinglishSuggester(sinhalaWords, sinhala, english, user)
        assertTrue(learned.isLearned("kohmd"))
        assertTrue(texts(learned.suggest("kohm")).toString(), "kohmd" in texts(learned.suggest("kohm")))
    }

    @Test
    fun `predicts the user's next singlish word`() {
        val pairs = NextWords().apply { repeat(3) { note("kohomada", "machan") } }
        val s = SinglishSuggester(sinhalaWords, sinhala, english, pairs = pairs)
        assertEquals(listOf("machan"), texts(s.predict("kohomada ")))
    }

    private val mixed = EnglishWithSinglish(english) { singlish }

    @Test
    fun `english mode notices singlish and leaves it alone`() {
        val s = mixed.suggest("gedara")
        assertTrue(s.singlish)
        assertNull("not corrected to an English word", s.autoCorrection)
        assertTrue(texts(s).toString(), "ගෙදර" in texts(s))
    }

    @Test
    fun `english mode keeps english words english`() {
        val s = mixed.suggest("the")
        assertFalse(s.singlish)
        assertEquals("the", s.candidates.first().text)
    }

    @Test
    fun `without singlish loaded english mode is plain english`() {
        val plain = EnglishWithSinglish(english) { null }
        assertFalse(plain.suggest("gedara").singlish)
    }

    @Test
    fun `the previous word tips a word both languages know`() {
        // "mama" is a word in both lists; here Singlish මම is far more common.
        assertTrue(mixed.looksSinglish("mama", "", null, singlish))
        assertTrue(mixed.looksSinglish("mama", "ගෙදර ", null, singlish))
    }
}
