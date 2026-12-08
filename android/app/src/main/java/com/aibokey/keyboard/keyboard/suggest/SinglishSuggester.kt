package com.aibokey.keyboard.keyboard.suggest

import com.aibokey.keyboard.keyboard.sinhala.SinhalaRomanizer
import java.util.Locale

/**
 * Suggestions for Singlish written in English letters ("kohomada machan"), the way most people chat.
 *
 * There is no hand-written Singlish word list: every word of the Sinhala dictionary is written the chat way by
 * [SinhalaRomanizer] (ගෙදර → gedara), in its usual spelling and the common alternatives (හොඳ → honda, hoda), and
 * words that end up spelled alike add up their counts. The result is searched with the same touch-aware decoder as
 * English, so slips and completions work the same way.
 *
 * The user's own spellings count most: Singlish has no fixed spelling ("kohomada", "kohomadha", "kohmd"), so words
 * the user types or picks are learned ([UserDictionary]) and so are the words they type after each other
 * ([NextWords]). Over time the strip follows how this user writes.
 *
 * Singlish spellings vary too much to correct anyone's, so [Suggestions.autoCorrection] is always null. The last
 * slot of the strip offers the word in Sinhala script (kohomada → කොහොමද), for when the user wants letters.
 *
 * Singlish chat mixes in English ("meeting eka cancel"), so a word that is much more likely English than Singlish
 * gets English suggestions instead (still without autocorrect, and without a Sinhala-script reading).
 */
class SinglishSuggester(
    sinhalaWords: WordList,
    /** Gives the Sinhala-script reading; null leaves it out. */
    private val sinhala: SinhalaSuggester? = null,
    /** Recognises English words typed in Singlish; null treats every word as Singlish. */
    private val english: EnglishSpeller? = null,
    private val user: UserDictionary? = null,
    pairs: NextWords? = null,
    /** Bundled pairs in Singlish spelling ([BundledPairs.mapWords] of the Sinhala ones). */
    bundled: BundledPairs? = null,
) : WordSuggester {

    private val speller = EnglishSpeller(romanize(sinhalaWords), user, pairs, fixes = emptyMap(), bundled = bundled)

    /** Sum of all frequencies, to turn a frequency into a probability (language detection). */
    val totalFrequency: Long get() = speller.totalFrequency

    /** How common [word] is as Singlish (0 if unknown), counting the user's learned words. */
    fun frequency(word: String): Int = speller.frequency(word)

    /** Whether the user has taught this Singlish spelling by typing or picking it. */
    fun isLearned(word: String): Boolean = user?.isLearned(word.lowercase(Locale.ROOT)) == true

    override fun suggest(typed: String, max: Int, taps: List<Tap>?, before: String): Suggestions {
        if (english != null && looksEnglish(typed)) {
            return english.suggest(typed, max, taps, before).copy(autoCorrection = null)
        }
        val found = speller.suggest(typed, max + 2, taps, before)
        // Another spelling of the same word (kohomada / kohomadha) is not a suggestion.
        val typedKey = spellingKey(typed)
        val candidates = found.candidates.filterIndexed { i, c -> i == 0 || spellingKey(c.text) != typedKey }
        val latin = found.copy(candidates = candidates.take(max), autoCorrection = null)
        if (max < 3) return latin
        val script = sinhalaReading(typed, before, found.typedIsKnown) ?: return latin
        val kept = candidates.filter { it.text != script }.take(max - 1)
        return latin.copy(candidates = kept + Candidate(script, Candidate.Source.DICTIONARY))
    }

    override fun predict(before: String, max: Int): Suggestions = speller.predict(before, max)

    /** A real English word, much more likely as English than as Singlish (Singlish mode expects Singlish). */
    private fun looksEnglish(typed: String): Boolean {
        val en = english ?: return false
        val word = typed.lowercase(Locale.ROOT)
        if (isLearned(word)) return false
        val englishFrequency = en.frequency(word)
        if (englishFrequency == 0) return false
        val pEnglish = englishFrequency.toDouble() / en.totalFrequency
        val pSinglish = frequency(word).toDouble() / totalFrequency
        return pEnglish > pSinglish * SINGLISH_PREFERENCE
    }

    /**
     * The word in Sinhala script: the corrected form when Sinhala typing would correct it, else the exact one. Only
     * for words that read as Sinhala (a known Singlish or Sinhala word, or one with a correction), not for typos.
     */
    private fun sinhalaReading(typed: String, before: String, knownSinglish: Boolean): String? {
        val suggester = sinhala ?: return null
        if (typed.length < MIN_READING_LENGTH || !typed.all { it in 'a'..'z' || it in 'A'..'Z' }) return null
        val keys = typed.lowercase(Locale.ROOT)
        val result = suggester.suggest(keys, before = before)
        result.autoCorrection?.takeIf(::isSinhala)?.let { return it }
        return result.typed.takeIf { isSinhala(it) && (knownSinglish || result.typedIsKnown) }
    }

    companion object {
        private const val MIN_READING_LENGTH = 2
        /** In Singlish mode, English must be this many times more likely than Singlish to count as English. */
        private const val SINGLISH_PREFERENCE = 10.0
        /** An alternative spelling (hoda for හොඳ) counts this much of the word's frequency; the usual one counts fully. */
        private const val ALTERNATIVE_SHARE = 0.5

        /** The Sinhala word list written in Singlish; words spelled alike add up (capped to fit an Int). */
        fun romanize(sinhalaWords: WordList): WordList {
            val counts = HashMap<String, Long>(sinhalaWords.size * 3)
            for (i in 0 until sinhalaWords.size) {
                val score = sinhalaWords.scores[i].toLong()
                SinhalaRomanizer.spellings(sinhalaWords.words[i]).forEachIndexed { n, latin ->
                    val share = if (n == 0) score else (score * ALTERNATIVE_SHARE).toLong().coerceAtLeast(1)
                    counts.merge(latin, share, Long::plus)
                }
            }
            return WordList.of(*counts.map { it.key to it.value.coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }.toTypedArray())
        }

        fun isSinhala(text: String): Boolean = text.any { it in '඀'..'෿' }

        /** Spellings that differ only in the usual optional letters (dh/d, th/t, v/w) give the same key. */
        internal fun spellingKey(word: String): String =
            word.lowercase(Locale.ROOT).replace("dh", "d").replace("th", "t").replace('v', 'w')
    }
}

/**
 * English suggestions that notice Singlish. Most people type Singlish on the English keyboard, and English autocorrect
 * would turn "ehema" or "wadak" into English words. When a word reads as Singlish rather than English here, the
 * strip shows Singlish suggestions instead and nothing is autocorrected; English words are handled as before.
 *
 * Deciding: a word is Singlish when the user taught it as Singlish, or when it is a common Singlish word and much
 * more likely here as Singlish than as English. Likelihoods are word frequencies over each list's total; an unknown
 * English word counts as a typo of its English correction, at a discount. The previous word moves the bar: after
 * Sinhala script or a Singlish word, Singlish is expected; after an English word, English is.
 */
class EnglishWithSinglish(
    val english: EnglishSpeller,
    private val singlish: () -> SinglishSuggester?,
) : WordSuggester {

    override fun suggest(typed: String, max: Int, taps: List<Tap>?, before: String): Suggestions {
        val en = english.suggest(typed, max, taps, before)
        val si = singlish() ?: return en
        if (!looksSinglish(typed, before, en.autoCorrection, si)) return en
        val singlishResult = si.suggest(typed, max, taps, before)
        return singlishResult.copy(autoCorrection = null, singlish = true)
    }

    override fun predict(before: String, max: Int): Suggestions = english.predict(before, max)

    /** Whether [typed] reads as Singlish, given the text [before] it and the English correction for it, if any. */
    fun looksSinglish(typed: String, before: String, englishCorrection: String?, si: SinglishSuggester): Boolean {
        val word = typed.lowercase(Locale.ROOT)
        if (word.length < MIN_LENGTH || !word.all { it in 'a'..'z' }) return false
        if (si.isLearned(word)) return true
        val singlishFrequency = si.frequency(word)
        if (singlishFrequency < MIN_SINGLISH_FREQUENCY) return false
        val englishEvidence = english.frequency(word).toDouble().takeIf { it > 0 }
            ?: englishCorrection?.let { english.frequency(it) * TYPO_DISCOUNT }
            ?: 0.0
        val pSinglish = singlishFrequency.toDouble() / si.totalFrequency
        val pEnglish = englishEvidence / english.totalFrequency
        return pSinglish > pEnglish * englishPreference(before, si)
    }

    /** How many times more likely Singlish must be than English, given the previous word. */
    private fun englishPreference(before: String, si: SinglishSuggester): Double {
        val previous = before.trimEnd().takeLastWhile { !it.isWhitespace() }.trim { !it.isLetter() }
        return when {
            previous.isEmpty() -> DEFAULT_PREFERENCE
            SinglishSuggester.isSinhala(previous) -> AFTER_SINHALA_PREFERENCE
            !previous.all { it in 'a'..'z' || it in 'A'..'Z' } -> DEFAULT_PREFERENCE
            isSinglishWord(previous, si) -> AFTER_SINGLISH_PREFERENCE
            english.frequency(previous) > 0 -> AFTER_ENGLISH_PREFERENCE
            else -> DEFAULT_PREFERENCE
        }
    }

    /** The previous word, judged without its own context: taught as Singlish, or Singlish and not English. */
    private fun isSinglishWord(word: String, si: SinglishSuggester): Boolean {
        val lower = word.lowercase(Locale.ROOT)
        if (lower.length < MIN_LENGTH) return false
        if (si.isLearned(lower)) return true
        val singlishFrequency = si.frequency(lower)
        val englishFrequency = english.frequency(lower)
        if (singlishFrequency < MIN_SINGLISH_FREQUENCY) return false
        return singlishFrequency.toDouble() / si.totalFrequency >
            englishFrequency.toDouble() / english.totalFrequency * DEFAULT_PREFERENCE
    }

    companion object {
        private const val MIN_LENGTH = 2
        /** Rarer romanized words are mostly Wikipedia names and spellings nobody chats in. */
        private const val MIN_SINGLISH_FREQUENCY = 500
        /** An unknown English word is this likely to be a typo of its correction (instead of Singlish). */
        private const val TYPO_DISCOUNT = 0.01
        private const val DEFAULT_PREFERENCE = 4.0
        private const val AFTER_ENGLISH_PREFERENCE = 10.0
        private const val AFTER_SINGLISH_PREFERENCE = 0.5
        private const val AFTER_SINHALA_PREFERENCE = 0.25
    }
}
