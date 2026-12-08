package com.aibokey.keyboard.keyboard.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Loads the real dictionary assets shipped in the app and checks suggestions users will actually see. */
class DictionaryAssetsTest {

    private val assets = File("src/main/assets")

    private val dictionaries = Dictionaries(
        open = { path -> File(assets, path).takeIf { it.isFile }?.inputStream() },
        userWords = { UserDictionary() },
    )

    private fun words(language: SuggestLanguage) =
        File(assets, language.asset!!).bufferedReader(Charsets.UTF_8).use { WordList.parse(it) }

    @Test
    fun `assets are present and sized as expected`() {
        val si = words(SuggestLanguage.SINHALA)
        val en = words(SuggestLanguage.ENGLISH)
        assertTrue("Sinhala words: ${si.size}", si.size in 30_000..150_000)
        assertTrue("English words: ${en.size}", en.size in 40_000..150_000)
        val siSet = si.words.toSet()
        listOf("කොහොමද", "වැඩ", "සඳහා", "හොඳ", "ඔයා", "ගෙදර", "ශ්‍රී", "ලංකාව").forEach {
            assertTrue("missing Sinhala word $it", it in siSet)
        }
        val enSet = en.words.toSet()
        listOf("the", "receive", "because", "don't", "keyboard").forEach { assertTrue("missing English word $it", it in enSet) }
    }

    @Test
    fun `chat-style Sinhala finds the intended word`() {
        val sinhala = dictionaries.load(SuggestLanguage.SINHALA)
        fun offered(keys: String) = sinhala.suggest(keys).candidates.map { it.text }
        assertTrue(offered("wada").toString(), "වැඩ" in offered("wada"))
        assertTrue(offered("lanka").toString(), "ලංකා" in offered("lanka"))
        assertTrue(offered("sinhala").toString(), "සිංහල" in offered("sinhala"))
        assertTrue(offered("hoda").toString(), "හොඳ" in offered("hoda"))
        assertTrue(offered("oya").toString(), "ඔයා" in offered("oya"))
        assertTrue(offered("kohomada").toString(), sinhala.suggest("kohomada").typedIsKnown)
    }

    /** The cases tested on a real phone (31 Oct 2026), against the shipped word list. */
    @Test
    fun `Sinhala autocorrect on real data`() {
        val sinhala = dictionaries.load(SuggestLanguage.SINHALA)
        fun fix(keys: String) = sinhala.suggest(keys).autoCorrection
        assertEquals("හොඳ", fix("hoda"))
        assertEquals("යනවා", fix("yanawa"))
        assertEquals("කෑම", fix("kema"))
        assertEquals("ලංකා", fix("lanka"))
        assertEquals("සිංහල", fix("sinhala"))
        assertEquals("බුද්ධ", fix("budda"))
        assertNull("ඔය is an everyday word", fix("oya"))
        assertNull("වඩා / වැඩ: ambiguous, the user picks", fix("wada"))
        assertNull("already right", fix("kohomada"))
        assertNull("already right", fix("gedara"))
    }

    @Test
    fun `fat finger and stretched letters on real data`() {
        val english = dictionaries.load(SuggestLanguage.ENGLISH)
        fun fix(typed: String) = english.suggest(typed).autoCorrection
        assertEquals("don't", fix("dknt"))
        assertEquals("don't", fix("dpnt"))
        assertEquals("don't", fix("dint"))
        assertEquals("so", fix("sooo"))
        assertEquals("hello", fix("helo"))
        assertEquals("this", fix("thsi"))
        assertEquals("tomorrow", fix("tomorow"))
        assertNull("real words stay", fix("tea"))
        assertNull("real words stay", fix("lets"))
    }

    @Test
    fun `mixed Sinhala and English on real data`() {
        val sinhala = dictionaries.load(SuggestLanguage.SINHALA)
        fun fix(keys: String, before: String = "") = sinhala.suggest(keys, before = before).autoCorrection
        assertEquals("meeting", fix("meeting"))
        assertEquals("office", fix("office"))
        assertEquals("cancel", fix("cancel", before = "meeting eka "))
        assertNull("මම", fix("mama"))
        assertNull("අපි", fix("api"))
        assertNull("කොහොමද", fix("kohomada"))
        assertNull("හරි", fix("hari"))
        assertEquals("මොකක්ද", fix("mokakkkkda"))
    }

    @Test
    fun `English typos are corrected`() {
        val english = dictionaries.load(SuggestLanguage.ENGLISH)
        assertEquals("the", english.suggest("teh").autoCorrection)
        assertEquals("receive", english.suggest("recieve").autoCorrection)
        assertEquals("because", english.suggest("becuase").autoCorrection)
        assertTrue(english.suggest("keyboard").typedIsKnown)
        // Corrections the decoder used to get wrong (probe of 7 Dec 2026).
        mapOf(
            "seperate" to "separate", "meating" to "meeting", "happend" to "happened", "definately" to "definitely",
            "tommorow" to "tomorrow", "freind" to "friend", "hte" to "the", "adn" to "and", "wich" to "which",
        ).forEach { (typo, fix) ->
            val result = english.suggest(typo)
            assertEquals(typo, fix, result.autoCorrection)
            assertEquals("$typo: the correction is the first suggestion", fix, result.candidates[1].text)
        }
        listOf("msg", "plz").forEach { assertNull("$it is left alone", english.suggest(it).autoCorrection) }
    }

    /** Singlish typed on the English keyboard (probe of 7 Dec 2026 against the shipped lists). */
    @Test
    fun `English mode recognises Singlish on real data`() {
        dictionaries.load(SuggestLanguage.SINGLISH)
        val english = dictionaries.load(SuggestLanguage.ENGLISH)
        listOf("kohomada", "machan", "mama", "ehema", "wadak", "gedara", "yanawa", "puluwan", "nisa", "hoda", "oyage")
            .forEach { word ->
                val s = english.suggest(word)
                assertTrue("$word should read as Singlish", s.singlish)
                assertNull("$word must not be corrected", s.autoCorrection)
            }
        listOf("the", "what", "meeting", "office", "home", "see").forEach { assertTrue(it, !english.suggest(it).singlish) }
        // English typos are still corrected.
        assertEquals("the", english.suggest("teh").autoCorrection)
        assertEquals("don't", english.suggest("dknt").autoCorrection)
        assertEquals("tomorrow", english.suggest("tomorow").autoCorrection)
    }

    @Test
    fun `Singlish mode on real data`() {
        val singlish = dictionaries.load(SuggestLanguage.SINGLISH)
        fun offered(typed: String) = singlish.suggest(typed).candidates.map { it.text }
        assertTrue(offered("gedar").toString(), "gedara" in offered("gedar"))
        assertTrue(offered("kohomada").toString(), "කොහොමද" in offered("kohomada"))
        assertTrue(offered("hoda").toString(), "හොඳ" in offered("hoda"))
        assertTrue("English words stay English", offered("meeting").none(SinglishSuggester::isSinhala))
        assertNull(singlish.suggest("gedra").autoCorrection)
    }

    @Test
    fun `bundled word pairs predict the next word before anything is learned`() {
        fun predicted(language: SuggestLanguage, before: String) =
            dictionaries.load(language).predict(before, 3).candidates.map { it.text }

        assertTrue(predicted(SuggestLanguage.ENGLISH, "thank ").toString(), "you" in predicted(SuggestLanguage.ENGLISH, "thank "))
        assertTrue(predicted(SuggestLanguage.ENGLISH, "going ").toString(), "to" in predicted(SuggestLanguage.ENGLISH, "going "))
        assertTrue("I keeps its capital", "I" in predicted(SuggestLanguage.ENGLISH, "what "))
        assertTrue("no prediction after punctuation", predicted(SuggestLanguage.ENGLISH, "thanks. ").isEmpty())
        assertTrue(predicted(SuggestLanguage.SINHALA, "ශ්‍රී ").toString(), "ලංකාවේ" in predicted(SuggestLanguage.SINHALA, "ශ්‍රී "))
        assertTrue(predicted(SuggestLanguage.SINGLISH, "shri ").toString(), "lankawe" in predicted(SuggestLanguage.SINGLISH, "shri "))
    }
}
