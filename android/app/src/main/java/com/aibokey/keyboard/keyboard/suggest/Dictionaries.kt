package com.aibokey.keyboard.keyboard.suggest

import com.aibokey.keyboard.keyboard.sinhala.SinhalaRomanizer
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Lazily loads one suggester per language from its dictionary asset. Loading reads and indexes tens of thousands of
 * words, so call [load] off the main thread; until it finishes [get] returns null and the keyboard simply shows no
 * suggestions. A missing asset gives an empty dictionary (the user's own words still work).
 *
 * @param open opens an asset by path (the app passes `context.assets::open`, tests read files).
 * @param userWords the user's learned words for a language.
 * @param userPairs the word pairs the user typed in a language (context and next-word prediction).
 */
class Dictionaries(
    private val open: (String) -> InputStream?,
    private val userWords: (SuggestLanguage) -> UserDictionary,
    private val userPairs: (SuggestLanguage) -> NextWords? = { null },
) {
    private val loaded = ConcurrentHashMap<SuggestLanguage, WordSuggester>()

    fun get(language: SuggestLanguage): WordSuggester? = loaded[language]

    /**
     * Loads [language] if needed and returns its suggester. Blocking: run on a background dispatcher.
     *
     * English notices Singlish once Singlish is loaded; Sinhala uses English to keep English words English; Singlish
     * is made from the Sinhala word list and uses Sinhala for the Sinhala-script reading.
     */
    @Synchronized
    fun load(language: SuggestLanguage): WordSuggester {
        loaded[language]?.let { return it }
        val suggester = when (language) {
            SuggestLanguage.ENGLISH -> EnglishWithSinglish(englishSpeller()) { loaded[SuggestLanguage.SINGLISH] as? SinglishSuggester }
            SuggestLanguage.SINHALA -> sinhalaSuggester()
            SuggestLanguage.SINGLISH -> SinglishSuggester(
                wordList(SuggestLanguage.SINHALA), sinhalaSuggester(), englishSpeller(), userWords(language),
                userPairs(language), singlishPairs(),
            )
        }
        loaded[language] = suggester
        return suggester
    }

    private var englishSpeller: EnglishSpeller? = null
    private var sinhalaSuggester: SinhalaSuggester? = null
    private var sinhalaWords: WordList? = null

    private fun englishSpeller(): EnglishSpeller = englishSpeller ?: EnglishSpeller(
        wordList(SuggestLanguage.ENGLISH), userWords(SuggestLanguage.ENGLISH), userPairs(SuggestLanguage.ENGLISH),
        bundled = bundledPairs(SuggestLanguage.ENGLISH),
    ).also { englishSpeller = it }

    // Sinhala needs English too, to keep English words English in mixed typing.
    private fun sinhalaSuggester(): SinhalaSuggester = sinhalaSuggester ?: SinhalaSuggester(
        wordList(SuggestLanguage.SINHALA), userWords(SuggestLanguage.SINHALA), englishSpeller(),
        userPairs(SuggestLanguage.SINHALA), bundledPairs(SuggestLanguage.SINHALA),
    ).also { sinhalaSuggester = it }

    private val bundled = HashMap<SuggestLanguage, BundledPairs>()

    /** The word pairs shipped for [language]; empty if the asset is missing. */
    private fun bundledPairs(language: SuggestLanguage): BundledPairs = bundled.getOrPut(language) {
        val asset = language.pairsAsset ?: return@getOrPut BundledPairs.EMPTY
        runCatching { open(asset)?.bufferedReader(Charsets.UTF_8)?.use { BundledPairs.parse(it) } }.getOrNull()
            ?: BundledPairs.EMPTY
    }

    /** The Sinhala pairs in Singlish spelling: a previous word under each common spelling, a next word as usual. */
    private fun singlishPairs(): BundledPairs = bundled.getOrPut(SuggestLanguage.SINGLISH) {
        bundledPairs(SuggestLanguage.SINHALA).mapWords(SinhalaRomanizer::spellings) { SinhalaRomanizer.romanize(it) }
    }

    /** The Sinhala list is read once and shared by Sinhala and Singlish; others are read when needed. */
    private fun wordList(language: SuggestLanguage): WordList {
        if (language == SuggestLanguage.SINHALA) sinhalaWords?.let { return it }
        val asset = language.asset ?: return WordList.EMPTY
        val words = runCatching {
            open(asset)?.bufferedReader(Charsets.UTF_8)?.use { WordList.parse(it) }
        }.getOrNull() ?: WordList.EMPTY
        if (language == SuggestLanguage.SINHALA) sinhalaWords = words
        return words
    }
}
