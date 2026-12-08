package com.aibokey.keyboard.keyboard.suggest

/** One word offered in the suggestion strip. */
data class Candidate(val text: String, val source: Source) {
    enum class Source {
        /** Exactly what the user typed (for Sinhala: the exact phonetic transliteration). Always offered first. */
        TYPED,
        DICTIONARY,
        /** A word the user has picked or typed often (local only). */
        LEARNED,
        /** A word predicted from the previous word (after Space). */
        PREDICTED,
    }
}

/**
 * Suggestions for the word being typed.
 *
 * @property candidates the typed word first, then the best alternatives, without duplicates.
 * @property typedIsKnown whether the typed word is in the dictionary or the user's words.
 * @property autoCorrection the replacement gentle autocorrect may apply at Space, or null when it should not.
 * @property singlish the word was typed in English mode but reads as Singlish (learn it as Singlish).
 */
data class Suggestions(
    val typed: String,
    val candidates: List<Candidate>,
    val typedIsKnown: Boolean,
    val autoCorrection: String?,
    val singlish: Boolean = false,
)

/**
 * Suggests words for one input language. Implementations are pure and thread-safe for reads, so they can run off
 * the main thread. Adding a language means adding a dictionary asset and a suggester; see [SuggestLanguage].
 */
interface WordSuggester {
    /**
     * @param typed what the user typed for the current word: Latin keystrokes for Sinhala phonetic, the word itself
     *   for English.
     * @param max total number of candidates, including the typed word.
     * @param taps where each letter was tapped, when known (improves fat-finger correction).
     * @param before the text just before the word (the previous word helps decide its language).
     */
    fun suggest(typed: String, max: Int = DEFAULT_MAX, taps: List<Tap>? = null, before: String = ""): Suggestions

    /**
     * Next-word predictions after a finished word: [before] is the text before the cursor, ending in whitespace.
     * The result has an empty [Suggestions.typed] and no typed candidate; empty when there is nothing to predict.
     */
    fun predict(before: String, max: Int = DEFAULT_MAX): Suggestions = Suggestions("", emptyList(), false, null)

    companion object {
        const val DEFAULT_MAX = 3
    }
}

/**
 * Input languages with suggestions, and where their dictionaries live in the app's assets. Singlish (Sinhala written
 * in English letters) has no file of its own: its words are made from the Sinhala dictionary ([SinglishSuggester]).
 */
enum class SuggestLanguage(val asset: String?, val pairsAsset: String?) {
    ENGLISH("dictionaries/en.tsv", "dictionaries/pairs_en.tsv"),
    SINHALA("dictionaries/si.tsv", "dictionaries/pairs_si.tsv"),
    /** Made from the Sinhala word list and pairs at load time. */
    SINGLISH(null, null),
}
