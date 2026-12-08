package com.aibokey.keyboard.keyboard.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UserWordsStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `saves changed words per language and reloads them`() {
        val dir = folder.newFolder("words")
        val store = UserWordsStore(dir)
        store.get(SuggestLanguage.SINHALA).notePicked("මචං")
        store.saveChanged()
        assertTrue(File(dir, "user_words_sinhala.tsv").isFile)
        assertFalse("untouched languages are not written", File(dir, "user_words_english.tsv").exists())

        val reloaded = UserWordsStore(dir)
        assertTrue(reloaded.get(SuggestLanguage.SINHALA).isLearned("මචං"))
        assertEquals(0, reloaded.get(SuggestLanguage.ENGLISH).count("මචං"))
    }

    @Test
    fun `clear all forgets everything on disk`() {
        val dir = folder.newFolder("words")
        val store = UserWordsStore(dir)
        store.get(SuggestLanguage.ENGLISH).notePicked("bruh")
        store.saveChanged()
        store.clearAll()
        store.saveChanged()
        assertFalse(File(dir, "user_words_english.tsv").exists())
        assertFalse(UserWordsStore(dir).get(SuggestLanguage.ENGLISH).isLearned("bruh"))
    }
}
