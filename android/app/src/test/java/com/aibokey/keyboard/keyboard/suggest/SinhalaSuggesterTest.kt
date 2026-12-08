package com.aibokey.keyboard.keyboard.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SinhalaSuggesterTest {

    private val words = WordList.of(
        "වැඩ" to 500, "වද" to 40, "වාද" to 30, "කොහොමද" to 300, "ඔයා" to 900, "ඔය" to 100, "හොඳ" to 800,
        "ගෙදර" to 400, "ගෙදරට" to 50, "ගෙදරින්" to 20,
    )

    private fun texts(s: Suggestions) = s.candidates.map { it.text }

    @Test
    fun `typed form first, then same-skeleton words by frequency`() {
        val s = SinhalaSuggester(words).suggest("wada")
        assertEquals(listOf("වද", "වැඩ", "වාද"), texts(s))
        assertEquals(Candidate.Source.TYPED, s.candidates.first().source)
        assertTrue(s.typedIsKnown)
        assertNull("a known word is never autocorrected", s.autoCorrection)
    }

    @Test
    fun `unknown chat spelling proposes the common word`() {
        val s = SinhalaSuggester(words).suggest("hoda")
        assertEquals("හොද", s.typed)
        assertFalse(s.typedIsKnown)
        assertEquals("හොඳ", s.candidates[1].text)
        assertEquals("හොඳ", s.autoCorrection)
    }

    @Test
    fun `long vowel dropped still finds the word`() {
        val s = SinhalaSuggester(words).suggest("oya")
        assertEquals(listOf("ඔය", "ඔයා"), texts(s).take(2))
        assertNull(s.autoCorrection)
    }

    @Test
    fun `completions when no word has the same skeleton`() {
        val s = SinhalaSuggester(words).suggest("gedar")
        assertEquals(listOf("ගෙදර්", "ගෙදර", "ගෙදරට"), texts(s))
        assertNull("completions are never autocorrected", s.autoCorrection)
    }

    @Test
    fun `learned words are offered and win over the dictionary`() {
        val user = UserDictionary()
        user.notePicked("මචං")
        val s = SinhalaSuggester(words, user).suggest("machan")
        assertEquals("මචං", s.candidates[1].text)
        assertEquals(Candidate.Source.LEARNED, s.candidates[1].source)

        user.notePicked("වාද")
        assertEquals("වාද", SinhalaSuggester(words, user).suggest("wada").candidates[1].text)
    }

    @Test
    fun `no duplicates and size limit respected`() {
        val s = SinhalaSuggester(words).suggest("wada", max = 2)
        assertEquals(2, s.candidates.size)
        assertEquals(s.candidates.size, texts(s).toSet().size)
    }

    @Test
    fun `a misspelling in the word list is still corrected when the right word is far more common`() {
        // The Wikipedia list contains misspellings such as හොද (260) next to හොඳ (7,926).
        val list = WordList.of("හොද" to 260, "හොඳ" to 7926, "ඔය" to 486, "ඔයා" to 8807, "යනව" to 19, "යනවා" to 8367)
        val s = SinhalaSuggester(list)
        assertEquals("හොඳ", s.suggest("hoda").autoCorrection)
        assertEquals("යනවා", s.suggest("yanawa").autoCorrection)
        assertNull("ඔය is a real everyday word: only suggested, not replaced", s.suggest("oya").autoCorrection)
        assertEquals("ඔයා", s.suggest("oya").candidates[1].text)
    }

    @Test
    fun `ambiguous chat spellings are suggested, not corrected`() {
        // wada: වඩා (more) and වැඩ (work) are both very common.
        val s = SinhalaSuggester(WordList.of("වඩා" to 11838, "වැඩ" to 8367, "වද" to 149)).suggest("wada")
        assertNull(s.autoCorrection)
        assertEquals(setOf("වඩා", "වැඩ"), s.candidates.drop(1).map { it.text }.toSet())
    }

    @Test
    fun `rare words never replace typing`() {
        val s = SinhalaSuggester(WordList.of("ඛේමා" to 15))
        assertNull(s.suggest("kema").autoCorrection)
        assertEquals("ඛේමා", s.suggest("kema").candidates[1].text)
    }

    @Test
    fun `chat e for ඇ finds the word`() {
        val s = SinhalaSuggester(WordList.of("කෑම" to 7486, "ඛේමා" to 15))
        assertEquals("කෑම", s.suggest("kema").autoCorrection)
    }

    @Test
    fun `a spelling the user taught is never corrected`() {
        val user = UserDictionary()
        user.notePicked("හොද")
        assertNull(SinhalaSuggester(WordList.of("හොඳ" to 7926), user).suggest("hoda").autoCorrection)
    }

    private val english = EnglishSpeller(
        WordList.of("meeting" to 97328, "office" to 141140, "me" to 6_000_000, "mama" to 20000, "the" to 22_000_000),
    )
    // A realistic total for the Sinhala list (the real one sums to millions), so probabilities compare fairly.
    private val mixed = SinhalaSuggester(
        WordList.of("සහ" to 1_000_000, "මම" to 9000, "මේ" to 9000, "කොහොමද" to 8000),
        english = english,
    )

    @Test
    fun `English words typed in Sinhala mode stay English`() {
        val s = mixed.suggest("meeting")
        assertEquals("meeting", s.autoCorrection)
        assertEquals("meeting", s.candidates[1].text)
        assertEquals("office", mixed.suggest("office").autoCorrection)
    }

    @Test
    fun `Sinhala words that are also English stay Sinhala`() {
        assertNull(mixed.suggest("mama").autoCorrection) // මම (I) is far more likely here than "mama"
        assertEquals("mama", mixed.suggest("mama").candidates.last().text) // ...but English is one tap away
        assertNull(mixed.suggest("kohomada").autoCorrection)
    }

    @Test
    fun `the previous word decides ambiguous short words`() {
        assertEquals("after a Sinhala word, me is මේ", "මේ", mixed.suggest("me", before = "මම ").autoCorrection)
        assertEquals("after an English word, me is English", "me", mixed.suggest("me", before = "call ").autoCorrection)
    }

    @Test
    fun `empty dictionary still returns the typed form`() {
        val s = SinhalaSuggester(WordList.EMPTY).suggest("kohomada")
        assertEquals(listOf("කොහොමද"), texts(s))
        assertNull(s.autoCorrection)
    }

    @Test
    fun `the previous word can make an ambiguous spelling clear`() {
        val list = WordList.of("වඩා" to 11838, "වැඩ" to 8367, "ලොකු" to 900)
        val pairs = NextWords()
        assertNull(SinhalaSuggester(list, pairs = pairs).suggest("wada", before = "ලොකු ").autoCorrection)
        repeat(2) { pairs.note("ලොකු", "වැඩ") }
        val s = SinhalaSuggester(list, pairs = pairs).suggest("wada", before = "ලොකු ")
        assertEquals("වැඩ", s.candidates[1].text)
        assertEquals("වැඩ", s.autoCorrection)
        // Elsewhere the usual order holds.
        assertEquals("වඩා", SinhalaSuggester(list, pairs = pairs).suggest("wada", before = "එයා ").candidates[1].text)
    }

    @Test
    fun `predicts the next sinhala word`() {
        val pairs = NextWords()
        repeat(2) { pairs.note("සුබ", "උදෑසනක්") }
        val s = SinhalaSuggester(words, pairs = pairs).predict("සුබ ")
        assertEquals(listOf("උදෑසනක්"), s.candidates.map { it.text })
    }
}
