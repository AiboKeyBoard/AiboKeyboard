package com.aibokey.keyboard.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.aibokey.keyboard.languages.LanguageCacheStore
import com.aibokey.keyboard.screen.OcrScript
import com.aibokey.keyboard.translation.Politeness
import com.aibokey.keyboard.translation.TranslationMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemePreference { SYSTEM, LIGHT, DARK }

/** What happens when a translation of the typed message is ready. */
enum class AfterTranslate {
    /** Show it; the user taps Insert. */
    REVIEW,
    /** Replace the typed message with it; the user sends. */
    INSERT,
    /** Replace the typed message and press the app's Send action when the field has one. */
    SEND,
}

enum class KeyboardHeight(val keyHeightDp: Int) { COMPACT(42), NORMAL(48), TALL(56) }

data class UserSettings(
    val sourceLanguage: String = "si",
    val targetLanguage: String = "en",
    val autoDetect: Boolean = false,
    val mode: TranslationMode = TranslationMode.NATURAL,
    val politeness: Politeness = Politeness.DEFAULT,
    val afterTranslate: AfterTranslate = AfterTranslate.SEND,
    /** Translate a just-copied message into [sourceLanguage] when the keyboard opens. */
    val translateCopied: Boolean = true,
    val allowMeteredNetwork: Boolean = true,
    val theme: ThemePreference = ThemePreference.SYSTEM,
    val keyboardHeight: KeyboardHeight = KeyboardHeight.NORMAL,
    val keyHaptics: Boolean = true,
    val favorites: Set<String> = emptySet(),
    val recents: List<String> = emptyList(),
    val onboardingComplete: Boolean = false,
    val screenScript: OcrScript = OcrScript.LATIN,
    val showKeyHints: Boolean = true,
    /** Word suggestions in the strip while typing (local, offline). */
    val suggestions: Boolean = true,
    /** Replace a misspelt word with the top suggestion at Space; Backspace right after undoes it. */
    val autoCorrect: Boolean = true,
    /** Remember words the user picks or types often (on this phone only). */
    val learnWords: Boolean = true,
    /** Keep recent copies (an hour) and pinned ones for the clipboard button, on this phone only. */
    val clipboardHistory: Boolean = true,
    /** A row of digits above the letters. */
    val numberRow: Boolean = false,
) {
    /** The source code sent to the backend. */
    val effectiveSource: String get() = if (autoDetect) "auto" else sourceLanguage
}

class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : LanguageCacheStore {

    private object Keys {
        val source = stringPreferencesKey("source_language")
        val target = stringPreferencesKey("target_language")
        val autoDetect = booleanPreferencesKey("auto_detect")
        val mode = stringPreferencesKey("mode")
        val politeness = stringPreferencesKey("politeness")
        /** Replaced by [afterTranslate]; still read so an earlier "review off" choice is kept. */
        val confirm = booleanPreferencesKey("confirm_before_insert")
        val afterTranslate = stringPreferencesKey("after_translate")
        val translateCopied = booleanPreferencesKey("translate_copied")
        val metered = booleanPreferencesKey("allow_metered")
        val theme = stringPreferencesKey("theme")
        val height = stringPreferencesKey("keyboard_height")
        val haptics = booleanPreferencesKey("key_haptics")
        val favorites = stringPreferencesKey("favorites")
        val recents = stringPreferencesKey("recents")
        val onboarding = booleanPreferencesKey("onboarding_complete")
        val languageCache = stringPreferencesKey("language_cache")
        val screenScript = stringPreferencesKey("screen_script")

        /** Legacy BYOK keys purged on startup; never written again. */
        val legacyApiProvider = stringPreferencesKey("api_provider")
        val legacyEncryptedApiKey = stringPreferencesKey("api_key_encrypted")
        val legacyApiKey = stringPreferencesKey("api_key")
        val keyHints = booleanPreferencesKey("key_hints")
        val suggestions = booleanPreferencesKey("suggestions")
        val autoCorrect = booleanPreferencesKey("auto_correct")
        val learnWords = booleanPreferencesKey("learn_words")
        val clipboardHistory = booleanPreferencesKey("clipboard_history")
        val numberRow = booleanPreferencesKey("number_row")
    }

    val settings: Flow<UserSettings> = dataStore.data.map { it.toSettings() }

    suspend fun current(): UserSettings = settings.first()

    suspend fun setSourceLanguage(code: String) = dataStore.edit { prefs ->
        val s = prefs.toSettings()
        if (code == s.targetLanguage) prefs[Keys.target] = s.sourceLanguage
        prefs[Keys.source] = code
        prefs[Keys.autoDetect] = false
        prefs.pushRecent(code)
    }

    suspend fun setTargetLanguage(code: String) = dataStore.edit { prefs ->
        val s = prefs.toSettings()
        if (code == s.sourceLanguage) prefs[Keys.source] = s.targetLanguage
        prefs[Keys.target] = code
        prefs.pushRecent(code)
    }

    /** Swapping always produces an explicit pair, so auto-detect is turned off. */
    suspend fun swapLanguages() = dataStore.edit { prefs ->
        val s = prefs.toSettings()
        prefs[Keys.source] = s.targetLanguage
        prefs[Keys.target] = s.sourceLanguage
        prefs[Keys.autoDetect] = false
    }

    suspend fun setAutoDetect(enabled: Boolean) = dataStore.edit { it[Keys.autoDetect] = enabled }
    suspend fun setMode(mode: TranslationMode) = dataStore.edit { it[Keys.mode] = mode.wire }
    suspend fun setPoliteness(value: Politeness) = dataStore.edit { it[Keys.politeness] = value.name }
    suspend fun setAfterTranslate(value: AfterTranslate) = dataStore.edit { it[Keys.afterTranslate] = value.name }
    suspend fun setTranslateCopied(enabled: Boolean) = dataStore.edit { it[Keys.translateCopied] = enabled }
    suspend fun setAllowMeteredNetwork(enabled: Boolean) = dataStore.edit { it[Keys.metered] = enabled }
    suspend fun setTheme(theme: ThemePreference) = dataStore.edit { it[Keys.theme] = theme.name }
    suspend fun setKeyboardHeight(height: KeyboardHeight) = dataStore.edit { it[Keys.height] = height.name }
    suspend fun setKeyHaptics(enabled: Boolean) = dataStore.edit { it[Keys.haptics] = enabled }
    suspend fun setOnboardingComplete() = dataStore.edit { it[Keys.onboarding] = true }
    suspend fun setScreenScript(script: OcrScript) = dataStore.edit { it[Keys.screenScript] = script.name }
    suspend fun setShowKeyHints(enabled: Boolean) = dataStore.edit { it[Keys.keyHints] = enabled }
    suspend fun setSuggestions(enabled: Boolean) = dataStore.edit { it[Keys.suggestions] = enabled }
    suspend fun setAutoCorrect(enabled: Boolean) = dataStore.edit { it[Keys.autoCorrect] = enabled }
    suspend fun setLearnWords(enabled: Boolean) = dataStore.edit { it[Keys.learnWords] = enabled }
    suspend fun setClipboardHistory(enabled: Boolean) = dataStore.edit { it[Keys.clipboardHistory] = enabled }
    suspend fun setNumberRow(enabled: Boolean) = dataStore.edit { it[Keys.numberRow] = enabled }

    /**
     * Deletes any previously stored user-supplied provider API key material left by older builds.
     * Call once at startup.
     */
    suspend fun purgeLegacyApiKeys() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.legacyApiProvider)
            prefs.remove(Keys.legacyEncryptedApiKey)
            prefs.remove(Keys.legacyApiKey)
        }
    }

    suspend fun toggleFavorite(code: String) = dataStore.edit { prefs ->
        val favorites = prefs.toSettings().favorites
        prefs[Keys.favorites] = (if (code in favorites) favorites - code else favorites + code).joinToString(",")
    }

    override suspend fun readLanguageCache(): String? = dataStore.data.first()[Keys.languageCache]

    override suspend fun writeLanguageCache(json: String?) {
        dataStore.edit { if (json == null) it.remove(Keys.languageCache) else it[Keys.languageCache] = json }
    }

    /** Deletes everything except completed onboarding. */
    suspend fun resetAll() = dataStore.edit { prefs ->
        val onboarded = prefs[Keys.onboarding] ?: false
        prefs.clear()
        if (onboarded) prefs[Keys.onboarding] = true
    }

    private fun MutablePreferences.pushRecent(code: String) {
        val recents = listOf(code) + (this[Keys.recents]?.split(',')?.filter { it.isNotBlank() && it != code } ?: emptyList())
        this[Keys.recents] = recents.take(MAX_RECENTS).joinToString(",")
    }

    private fun Preferences.toSettings(): UserSettings {
        val defaults = UserSettings()
        return UserSettings(
            sourceLanguage = this[Keys.source] ?: defaults.sourceLanguage,
            targetLanguage = this[Keys.target] ?: defaults.targetLanguage,
            autoDetect = this[Keys.autoDetect] ?: defaults.autoDetect,
            mode = TranslationMode.fromWire(this[Keys.mode]),
            politeness = this[Keys.politeness]?.let { runCatching { Politeness.valueOf(it) }.getOrNull() } ?: defaults.politeness,
            afterTranslate = this[Keys.afterTranslate]?.let { runCatching { AfterTranslate.valueOf(it) }.getOrNull() }
                ?: if (this[Keys.confirm] == false) AfterTranslate.INSERT else defaults.afterTranslate,
            translateCopied = this[Keys.translateCopied] ?: defaults.translateCopied,
            allowMeteredNetwork = this[Keys.metered] ?: defaults.allowMeteredNetwork,
            theme = this[Keys.theme]?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() } ?: defaults.theme,
            keyboardHeight = this[Keys.height]?.let { runCatching { KeyboardHeight.valueOf(it) }.getOrNull() } ?: defaults.keyboardHeight,
            keyHaptics = this[Keys.haptics] ?: defaults.keyHaptics,
            favorites = this[Keys.favorites]?.split(',')?.filter { it.isNotBlank() }?.toSet() ?: emptySet(),
            recents = this[Keys.recents]?.split(',')?.filter { it.isNotBlank() } ?: emptyList(),
            onboardingComplete = this[Keys.onboarding] ?: false,
            screenScript = this[Keys.screenScript]?.let { runCatching { OcrScript.valueOf(it) }.getOrNull() } ?: defaults.screenScript,
            showKeyHints = this[Keys.keyHints] ?: defaults.showKeyHints,
            suggestions = this[Keys.suggestions] ?: defaults.suggestions,
            autoCorrect = this[Keys.autoCorrect] ?: defaults.autoCorrect,
            learnWords = this[Keys.learnWords] ?: defaults.learnWords,
            clipboardHistory = this[Keys.clipboardHistory] ?: defaults.clipboardHistory,
            numberRow = this[Keys.numberRow] ?: defaults.numberRow,
        )
    }

    companion object {
        const val MAX_RECENTS = 6
    }
}
