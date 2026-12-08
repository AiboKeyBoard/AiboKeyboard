package com.aibokey.keyboard.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.aibokey.keyboard.translation.Politeness
import com.aibokey.keyboard.translation.TranslationMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.store(): DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = backgroundScope) {
        tmp.newFile("settings.preferences_pb").also { it.delete() }
    }

    private fun TestScope.repository(): SettingsRepository = SettingsRepository(store())

    @Test
    fun `defaults are private and conservative`() = runTest {
        val repo = repository()
        val s = repo.current()
        assertEquals("si", s.sourceLanguage)
        assertEquals("en", s.targetLanguage)
        assertEquals(TranslationMode.NATURAL, s.mode)
        assertEquals(AfterTranslate.SEND, s.afterTranslate)
        assertTrue(s.translateCopied)
        assertFalse(s.autoDetect)
        assertFalse(s.onboardingComplete)
    }

    @Test
    fun `choosing the target as source swaps instead of creating a same-language pair`() = runTest {
        val repo = repository()
        repo.setSourceLanguage("en")
        val s = repo.current()
        assertEquals("en", s.sourceLanguage)
        assertEquals("si", s.targetLanguage)

        repo.setTargetLanguage("en")
        val t = repo.current()
        assertEquals("si", t.sourceLanguage)
        assertEquals("en", t.targetLanguage)
    }

    @Test
    fun `swap exchanges the pair and disables auto detect`() = runTest {
        val repo = repository()
        repo.setAutoDetect(true)
        assertEquals("auto", repo.current().effectiveSource)
        repo.swapLanguages()
        val s = repo.current()
        assertEquals("en", s.sourceLanguage)
        assertEquals("si", s.targetLanguage)
        assertFalse(s.autoDetect)
        assertEquals("en", s.effectiveSource)
    }

    @Test
    fun `recents are most-recent-first, unique and bounded`() = runTest {
        val repo = repository()
        listOf("ja", "ko", "fr", "de", "es", "it", "pt", "ja").forEach { repo.setTargetLanguage(it) }
        val recents = repo.current().recents
        assertEquals(SettingsRepository.MAX_RECENTS, recents.size)
        assertEquals("ja", recents.first())
        assertEquals(recents.distinct(), recents)
    }

    @Test
    fun `favorites toggle`() = runTest {
        val repo = repository()
        repo.toggleFavorite("ja")
        repo.toggleFavorite("ko")
        assertEquals(setOf("ja", "ko"), repo.current().favorites)
        repo.toggleFavorite("ja")
        assertEquals(setOf("ko"), repo.current().favorites)
    }

    @Test
    fun `preferences round trip`() = runTest {
        val repo = repository()
        repo.setMode(TranslationMode.DIRECT)
        repo.setPoliteness(Politeness.POLITE)
        repo.setAfterTranslate(AfterTranslate.REVIEW)
        repo.setTranslateCopied(false)
        repo.setAllowMeteredNetwork(false)
        repo.setTheme(ThemePreference.DARK)
        repo.setKeyboardHeight(KeyboardHeight.TALL)
        repo.setKeyHaptics(false)
        val s = repo.current()
        assertEquals(TranslationMode.DIRECT, s.mode)
        assertEquals(Politeness.POLITE, s.politeness)
        assertEquals(AfterTranslate.REVIEW, s.afterTranslate)
        assertFalse(s.translateCopied)
        assertFalse(s.allowMeteredNetwork)
        assertEquals(ThemePreference.DARK, s.theme)
        assertEquals(KeyboardHeight.TALL, s.keyboardHeight)
        assertFalse(s.keyHaptics)
    }

    @Test
    fun `reset clears everything except onboarding`() = runTest {
        val repo = repository()
        repo.setOnboardingComplete()
        repo.setTargetLanguage("ja")
        repo.toggleFavorite("ja")
        repo.writeLanguageCache("{}")

        repo.resetAll()

        val s = repo.current()
        assertTrue(s.onboardingComplete)
        assertEquals("en", s.targetLanguage)
        assertTrue(s.favorites.isEmpty())
        assertTrue(s.recents.isEmpty())
        assertNull(repo.readLanguageCache())
    }

    @Test
    fun `purge removes legacy api key material`() = runTest {
        val store = store()
        store.edit {
            it[stringPreferencesKey("api_key")] = "plain-legacy"
            it[stringPreferencesKey("api_key_encrypted")] = "sealed:cipher"
            it[stringPreferencesKey("api_provider")] = "DEEPSEEK"
            it[stringPreferencesKey("source_language")] = "ja"
        }
        val repo = SettingsRepository(store)

        repo.purgeLegacyApiKeys()

        val prefs = store.data.first()
        assertNull(prefs[stringPreferencesKey("api_key")])
        assertNull(prefs[stringPreferencesKey("api_key_encrypted")])
        assertNull(prefs[stringPreferencesKey("api_provider")])
        assertEquals("ja", prefs[stringPreferencesKey("source_language")])
        assertEquals("ja", repo.current().sourceLanguage)
    }
}
