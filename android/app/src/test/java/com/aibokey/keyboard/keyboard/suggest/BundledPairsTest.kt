package com.aibokey.keyboard.keyboard.suggest

import com.aibokey.keyboard.keyboard.sinhala.SinhalaRomanizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledPairsTest {

    private fun pairs(text: String) = BundledPairs.parse(text.reader().buffered())

    private val english = pairs(
        """
        good	*	100
        good	morning	40
        good	night	20
        good	luck	10
        i	*	50
        i	am	20
        i	I	1
        broken line
        x	y	notanumber
        """.trimIndent(),
    )

    @Test
    fun `probabilities use the previous word's total`() {
        assertEquals(0.4, english.probability("good", "morning"), 1e-9)
        assertEquals(0.4, english.probability("Good", "MORNING"), 1e-9)
        assertEquals(0.0, english.probability("good", "evening"), 1e-9)
        assertEquals(0.0, english.probability("bad", "morning"), 1e-9)
    }

    @Test
    fun `predictions are the strongest followers in dictionary spelling`() {
        assertEquals(listOf("morning", "night"), english.predict("good", 2))
        assertEquals(listOf("am", "I"), english.predict("i", 3))
        assertTrue(english.predict("unknown", 3).isEmpty())
    }

    @Test
    fun `the user's habits outrank bundled pairs, and both are offered`() {
        val user = NextWords()
        repeat(3) { user.note("good", "luck") }
        val context = ContextPairs(user, english)
        assertEquals(listOf("luck", "morning", "night"), context.predict("good", 3))
        assertTrue(context.strength("good", "luck") > context.strength("good", "morning"))
        assertEquals(ContextPairs.BUNDLED_WEIGHT * 0.4, context.strength("good", "morning"), 1e-9)
    }

    @Test
    fun `with nothing learned, prediction comes from the bundled pairs`() {
        val context = ContextPairs(NextWords(), english)
        assertEquals(listOf("morning", "night", "luck"), context.predict("good", 3))
    }

    @Test
    fun `the speller predicts and uses context from bundled pairs`() {
        val words = WordList.of("good" to 500, "morning" to 100, "mourning" to 150, "night" to 200, "luck" to 100)
        val speller = EnglishSpeller(words, bundled = english)
        assertEquals(listOf("morning", "night", "luck"), speller.predict("good ", 3).candidates.map { it.text })

        fun order(before: String): List<String> =
            speller.suggest("mo", 4, before = before).candidates.map { it.text }.filter { it.endsWith("ning") }
        assertEquals("without context the more common word leads", listOf("mourning", "morning"), order(""))
        assertEquals("after good, morning leads", listOf("morning", "mourning"), order("good "))
    }

    @Test
    fun `sinhala pairs become singlish pairs under every common spelling`() {
        val sinhala = pairs("හොඳ\t*\t10\nහොඳ\tවැඩ\t5\nගෙදර\t*\t8\nගෙදර\tයනවා\t4\n")
        val singlish = sinhala.mapWords(SinhalaRomanizer::spellings) { SinhalaRomanizer.romanize(it) }
        assertEquals(listOf("wada"), singlish.predict("honda", 3))
        assertEquals(listOf("wada"), singlish.predict("hoda", 3))
        assertEquals(listOf("yanawa"), singlish.predict("gedara", 3))
        assertEquals(0.5, singlish.probability("gedara", "yanawa"), 1e-9)
    }

    @Test
    fun `an empty file gives no pairs`() {
        assertEquals(0, pairs("").size)
        assertTrue(ContextPairs.of(null, null) == null)
    }
}
