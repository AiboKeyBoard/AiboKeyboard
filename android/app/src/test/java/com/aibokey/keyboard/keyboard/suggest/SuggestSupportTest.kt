package com.aibokey.keyboard.keyboard.suggest

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class UserDictionaryTest {

    @Test
    fun `picking learns at once, typing needs three times`() {
        val d = UserDictionary()
        d.notePicked("මචං")
        assertTrue(d.isLearned("මචං"))
        d.noteTyped("bruh"); d.noteTyped("bruh")
        assertFalse(d.isLearned("bruh"))
        d.noteTyped("bruh")
        assertTrue(d.isLearned("bruh"))
        assertEquals(setOf("මචං", "bruh"), d.learnedWords().keys)
    }

    @Test
    fun `round trip, forget and clear`() {
        val d = UserDictionary()
        d.notePicked("a"); d.noteTyped("b")
        val restored = UserDictionary.parse(d.serialize())
        assertEquals(3, restored.count("a"))
        assertEquals(1, restored.count("b"))
        restored.forget("a")
        assertEquals(0, restored.count("a"))
        restored.clear()
        assertTrue(restored.learnedWords().isEmpty())
        assertEquals(0, UserDictionary.parse("garbage\n\tno\nx\tnot-a-number").learnedWords().size)
    }

    @Test
    fun `keeps the most used words when full`() {
        val d = UserDictionary(maxWords = 2)
        d.notePicked("keep1"); d.notePicked("keep2"); d.noteTyped("drop")
        assertEquals(0, d.count("drop"))
        assertEquals(3, d.count("keep1"))
    }

    @Test
    fun `version changes only when the learned set changes`() {
        val d = UserDictionary()
        val v0 = d.version
        d.noteTyped("x")
        assertEquals(v0, d.version)
        d.notePicked("x")
        assertTrue(d.version != v0)
        assertTrue(d.isDirty)
        d.serialize()
        assertFalse(d.isDirty)
    }
}

class DictionariesTest {

    @Test
    fun `loads assets lazily and tolerates a missing file`() {
        val assets = mapOf(SuggestLanguage.SINHALA.asset!! to "# comment\nකොහොමද\t5\nවැඩ\t9\n")
        val dictionaries = Dictionaries(
            open = { path -> assets[path]?.let { ByteArrayInputStream(it.toByteArray(Charsets.UTF_8)) } },
            userWords = { UserDictionary() },
        )
        assertNull(dictionaries.get(SuggestLanguage.SINHALA))
        val sinhala = dictionaries.load(SuggestLanguage.SINHALA)
        assertTrue(sinhala.suggest("kohomada").typedIsKnown)
        assertEquals("වැඩ", sinhala.suggest("wada").candidates[1].text)
        assertNotNull(dictionaries.get(SuggestLanguage.SINHALA))

        val english = dictionaries.load(SuggestLanguage.ENGLISH)
        assertEquals(listOf("teh"), english.suggest("teh").candidates.map { it.text })
    }

    @Test
    fun `word list merges duplicates and normalises`() {
        val list = WordList.parse("a\t1\na\t5\n\n# x\nb\n".reader().buffered())
        assertEquals(listOf("a", "b"), list.words.toList())
        assertEquals(listOf(5, 1), list.scores.toList())
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SuggestionRunnerTest {

    private val echo = object : WordSuggester {
        override fun suggest(typed: String, max: Int, taps: List<Tap>?, before: String) =
            Suggestions(typed, listOf(Candidate(typed, Candidate.Source.TYPED)), typedIsKnown = false, autoCorrection = null)
    }

    @Test
    fun `only the latest request is published`() = runTest {
        val runner = SuggestionRunner(this, StandardTestDispatcher(testScheduler))
        runner.request(echo, "k")
        runner.request(echo, "ko")
        runner.request(echo, "koh")
        advanceUntilIdle()
        assertEquals("koh", runner.state.value?.typed)
    }

    @Test
    fun `clear and empty input publish nothing`() = runTest {
        val runner = SuggestionRunner(this, StandardTestDispatcher(testScheduler))
        runner.request(echo, "k")
        runner.clear()
        advanceUntilIdle()
        assertNull(runner.state.value)
        runner.request(echo, "")
        advanceUntilIdle()
        assertNull(runner.state.value)
        runner.request(null, "k")
        advanceUntilIdle()
        assertNull(runner.state.value)
    }
}
