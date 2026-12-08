package com.aibokey.keyboard.keyboard.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishSpellerTest {

    private val speller = EnglishSpeller(
        WordList.of(
            "the" to 1000, "there" to 900, "then" to 500, "help" to 400, "hello" to 300, "don't" to 200,
            "what's" to 150, "apple" to 100, "receive" to 50, "helper" to 50, "recipe" to 40, "tea" to 60, "dint" to 1,
        ),
    )

    private fun texts(s: Suggestions) = s.candidates.map { it.text }

    @Test
    fun `swapped letters are corrected`() {
        val s = speller.suggest("teh")
        assertEquals("teh", s.candidates.first().text)
        assertTrue("the" in texts(s))
        assertEquals("the", s.autoCorrection)
        assertEquals("receive", speller.suggest("recieve").autoCorrection)
    }

    @Test
    fun `likely typos beat equally common words`() {
        // the / tea / ten are equally common here: a swap (teh → the) is a likelier slip than h → a.
        val tied = EnglishSpeller(WordList.of("the" to 100, "tea" to 100, "ten" to 100))
        assertEquals("the", tied.suggest("teh").autoCorrection)
        // Neighbouring key (w next to e) beats a distant one.
        val keys = EnglishSpeller(WordList.of("west" to 100, "vest" to 100))
        assertEquals("west", keys.suggest("eest").autoCorrection)
    }

    @Test
    fun `fat finger on a neighbouring key, with the apostrophe missing`() {
        // Realistic subtitle counts: "dint" is a real but very rare word.
        val s = EnglishSpeller(WordList.of("the" to 22_761_659, "don't" to 4_158_644, "dent" to 2259, "dint" to 169))
        // k, i and p are all next to o: each typo still means don't.
        assertEquals("don't", s.suggest("dknt").autoCorrection)
        assertEquals("don't", s.suggest("dint").autoCorrection)
        assertEquals("don't", s.suggest("dpnt").autoCorrection)
    }

    @Test
    fun `a real word is not auto-corrupted into a more common one`() {
        val s = EnglishSpeller(WordList.of("the" to 22_761_659, "tea" to 59_277, "lets" to 14_876, "let's" to 511_578))
        assertNull(s.suggest("tea").autoCorrection)
        assertNull(s.suggest("lets").autoCorrection)
        assertEquals("let's", s.suggest("lets").candidates[1].text)
    }

    @Test
    fun `stretched letters`() {
        assertEquals("hello", speller.suggest("hellooooo").autoCorrection)
    }

    @Test
    fun `capitalisation is kept`() {
        assertEquals("The", speller.suggest("Teh").autoCorrection)
        assertEquals("THE", speller.suggest("TEH").autoCorrection)
        assertEquals("HELLO", EnglishSpeller.matchCase("HELO", "hello"))
    }

    @Test
    fun `i and missing apostrophes are fixed`() {
        assertEquals("I", speller.suggest("i").autoCorrection)
        assertEquals("I'm", speller.suggest("im").autoCorrection)
        assertEquals("I'm", speller.suggest("Im").autoCorrection)
        assertEquals("what's", speller.suggest("whats").autoCorrection)
        assertEquals("What's", speller.suggest("Whats").autoCorrection)
        assertEquals("can't", speller.suggest("cant").autoCorrection)
        assertEquals("can't", speller.suggest("cant").candidates[1].text)
        assertNull("already correct", speller.suggest("I").autoCorrection)
    }

    @Test
    fun `missing apostrophe is found`() {
        assertEquals("don't", speller.suggest("dont").autoCorrection)
    }

    @Test
    fun `known words are not corrected but get completions`() {
        val s = speller.suggest("help")
        assertTrue(s.typedIsKnown)
        assertNull(s.autoCorrection)
        assertTrue(texts(s).toString(), "helper" in texts(s))
    }

    @Test
    fun `prefixes get completions ordered by frequency`() {
        val s = speller.suggest("hel")
        assertEquals(listOf("hel", "help", "hello"), texts(s))
    }

    @Test
    fun `two typos in one word are still found`() {
        val s = speller.suggest("aplpee")
        assertTrue(texts(s).toString(), "apple" in texts(s))
    }

    @Test
    fun `non-words are left alone`() {
        assertEquals(listOf("a1"), texts(speller.suggest("a1")))
        assertEquals(listOf("@me"), texts(speller.suggest("@me")))
    }

    @Test
    fun `learned words count as known`() {
        val user = UserDictionary()
        user.notePicked("linguaflow")
        val s = EnglishSpeller(WordList.of("the" to 1), user).suggest("linguaflow")
        assertTrue(s.typedIsKnown)
        assertNull(s.autoCorrection)
        assertTrue("linguaflow" in texts(EnglishSpeller(WordList.of("the" to 1), user).suggest("lingua")))
    }

    @Test
    fun `the previous word changes the order of suggestions`() {
        val pairs = NextWords()
        val speller = EnglishSpeller(WordList.of("help" to 150, "hello" to 100), pairs = pairs)
        assertEquals("help", speller.suggest("hel", before = "say ").candidates[1].text)
        repeat(3) { pairs.note("say", "hello") }
        assertEquals("hello", speller.suggest("hel", before = "say ").candidates[1].text)
        assertEquals("help", speller.suggest("hel", before = "please ").candidates[1].text)
    }

    @Test
    fun `predicts the next word after a space`() {
        val pairs = NextWords()
        repeat(2) { pairs.note("see", "you") }
        repeat(2) { pairs.note("i", "im") }
        val s = EnglishSpeller(WordList.of("you" to 100), pairs = pairs)
        assertEquals(listOf("you"), s.predict("see ").candidates.map { it.text })
        assertEquals(Candidate.Source.PREDICTED, s.predict("see ").candidates.first().source)
        assertEquals("fixed spelling", listOf("I'm"), s.predict("and i ").candidates.map { it.text })
        assertTrue(s.predict("see").candidates.isEmpty())
        assertTrue(s.predict("Bye. ").candidates.isEmpty())
    }

    @Test
    fun `corrections keep the first letter and short words allow one slip`() {
        assertTrue(EnglishSpeller.safeToCorrect("teh", "the", 1.4))
        assertTrue("first two letters swapped", EnglishSpeller.safeToCorrect("hte", "the", 1.4))
        assertFalse("a dropped first letter is not a slip", EnglishSpeller.safeToCorrect("meating", "eating", 2.6))
        assertFalse(EnglishSpeller.safeToCorrect("seperate", "desperate", 2.6))
        assertFalse("two slips in a short word", EnglishSpeller.safeToCorrect("msg", "may", 3.4))
        assertTrue("two slips in a longer word are fine", EnglishSpeller.safeToCorrect("definately", "definitely", 3.4))
    }
}
