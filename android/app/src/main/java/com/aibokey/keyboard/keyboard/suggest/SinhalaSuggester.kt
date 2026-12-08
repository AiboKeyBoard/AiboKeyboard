package com.aibokey.keyboard.keyboard.suggest

import com.aibokey.keyboard.keyboard.sinhala.SinhalaPhonetic

/**
 * Suggestions for Sinhala phonetic typing. The typed keys are transliterated exactly (always the first candidate),
 * then dictionary words with the same [SinhalaSkeleton] are offered, most common first: `wada` → වද (typed), වැඩ ...
 * If few words match, words that start with the typed skeleton (completions) and words one letter away follow.
 *
 * Context: a word the user often typed after the previous word scores higher ([NextWords]), so after "loku"
 * the strip can lead with වැඩ rather than the generally more common වඩා. The same pairs drive next-word prediction.
 *
 * Autocorrect is only proposed when the exact form is not a known word and a same-skeleton word is reasonably
 * common, so a real word the user typed is never replaced.
 */
class SinhalaSuggester(
    words: WordList,
    private val user: UserDictionary? = null,
    /** English dictionary, used to keep English words English when they are typed in Sinhala mode. */
    private val english: EnglishSpeller? = null,
    pairs: NextWords? = null,
    /** Word pairs shipped with the app, so context and prediction work before anything is learned. */
    bundled: BundledPairs? = null,
) : WordSuggester {

    private val context = ContextPairs.of(pairs, bundled)

    private val words: Array<String> = words.words
    private val scores: IntArray = words.scores
    private val totalScore: Long = words.scores.sumOf { it.toLong() }.coerceAtLeast(1)
    private val wordIndex: Map<String, Int> = HashMap<String, Int>(words.size * 2).apply {
        this@SinhalaSuggester.words.forEachIndexed { i, w -> put(w, i) }
    }

    /** skeleton → word indexes, most common first. */
    private val bySkeleton: Map<String, IntArray>
    private val sortedSkeletons: Array<String>

    init {
        val groups = HashMap<String, MutableList<Int>>(words.size * 2)
        for (i in this.words.indices) {
            for (key in SinhalaSkeleton.keys(this.words[i])) groups.getOrPut(key) { ArrayList(2) }.add(i)
        }
        bySkeleton = groups.mapValues { (_, list) -> list.sortedByDescending { scores[it] }.toIntArray() }
        sortedSkeletons = bySkeleton.keys.toTypedArray().also { it.sort() }
    }

    @Volatile
    private var userIndex: Pair<Int, Map<String, List<String>>> = -1 to emptyMap()

    override fun suggest(typed: String, max: Int, taps: List<Tap>?, before: String): Suggestions {
        val sinhala = suggestSinhala(typed, max, NextWords.previousWord(before))
        return withEnglish(typed, sinhala, max, before)
    }

    /**
     * Mixed Sinhala/English: when the keys typed in Sinhala mode spell an English word that is much more likely
     * here than any Sinhala reading of them ("meeting", "office"), the English word is offered first and becomes the
     * autocorrection (Space keeps it English; Backspace right after brings the Sinhala back). Otherwise the English
     * word is still offered in the last slot so the user can pick it.
     *
     * Likelihoods are word frequencies in each dictionary, divided by the dictionary's total. The keyboard is in
     * Sinhala mode, so English must win by a factor; the previous word shifts that: after a Sinhala word, "me" is
     * මේ, after an English word it is "me". Very short words need stronger evidence.
     */
    private fun withEnglish(typed: String, sinhala: Suggestions, max: Int, before: String): Suggestions {
        val en = english ?: return sinhala
        if (typed.isEmpty() || !typed.all { it in 'a'..'z' || it in 'A'..'Z' } || max <= 1) return sinhala
        val enFrequency = en.frequency(typed)
        if (enFrequency < MIN_ENGLISH_FREQUENCY || user?.isLearned(sinhala.typed) == true) return sinhala

        val sinhalaWords = listOf(sinhala.typed) + sinhala.candidates.drop(1).map { it.text }
        val siFrequency = sinhalaWords.maxOf { w -> wordIndex[w]?.let { scores[it] } ?: 0 }
        val pEnglish = enFrequency.toDouble() / en.totalFrequency
        val pSinhala = siFrequency.toDouble() / totalScore
        val context = contextBias(before)
        // Very short words are ambiguous, unless the previous word was English.
        val bias = context * if (typed.length <= 2 && context != AFTER_ENGLISH_BIAS) SHORT_WORD_BIAS else 1.0
        val englishWins = pEnglish > pSinhala * bias

        val englishCandidate = Candidate(typed, Candidate.Source.DICTIONARY)
        val others = sinhala.candidates.drop(1).filter { it.text != typed }
        return if (englishWins) {
            sinhala.copy(
                candidates = (listOf(sinhala.candidates.first(), englishCandidate) + others).take(max),
                autoCorrection = typed,
            )
        } else {
            val kept = others.take((max - 2).coerceAtLeast(0))
            sinhala.copy(candidates = listOf(sinhala.candidates.first()) + kept + englishCandidate)
        }
    }

    /** How much more likely English must be than Sinhala, given the language of the previous word. */
    private fun contextBias(before: String): Double {
        val previous = before.trimEnd().takeLastWhile { !it.isWhitespace() }
        return when {
            previous.any { it in '඀'..'෿' } -> AFTER_SINHALA_BIAS
            previous.any { it in 'a'..'z' || it in 'A'..'Z' } -> AFTER_ENGLISH_BIAS
            else -> DEFAULT_BIAS
        }
    }

    override fun predict(before: String, max: Int): Suggestions {
        val previous = NextWords.previousWord(before) ?: return Suggestions("", emptyList(), false, null)
        val predicted = context?.predict(previous, max).orEmpty()
        return Suggestions("", predicted.map { Candidate(it, Candidate.Source.PREDICTED) }, false, null)
    }

    /** How much more likely [word] is after [previous]: 1 when the user never typed that pair. */
    private fun contextFactor(previous: String?, word: String): Double {
        if (previous == null || context == null) return 1.0
        return 1.0 + CONTEXT_FACTOR * context.strength(previous, word)
    }

    private fun suggestSinhala(typed: String, max: Int, previous: String?): Suggestions {
        val exact = SinhalaPhonetic.transliterate(typed)
        val known = exact in wordIndex || user?.isLearned(exact) == true
        if (exact.isBlank() || max <= 1) {
            return Suggestions(exact, listOf(Candidate(exact, Candidate.Source.TYPED)), known, null)
        }
        val key = SinhalaSkeleton.of(exact)
        val scored = HashMap<String, Double>()
        val sources = HashMap<String, Candidate.Source>()

        fun offer(word: String, base: Double, source: Candidate.Source) {
            if (word == exact) return
            val score = base * contextFactor(previous, word)
            if (score > (scored[word] ?: Double.NEGATIVE_INFINITY)) {
                scored[word] = score
                sources[word] = source
            }
        }

        // 1. Same skeleton: the spellings the user most likely meant.
        bySkeleton[key]?.forEach { offer(words[it], weight(it), Candidate.Source.DICTIONARY) }
        learnedBySkeleton()[key]?.forEach { offer(it, userWeight(it), Candidate.Source.LEARNED) }
        // Autocorrect needs a clear winner: if another word with the same skeleton is nearly as common (wada: වඩා
        // 11,838 vs වැඩ 8,367), the user must choose from the strip instead.
        val sameSkeleton = scored.entries.sortedByDescending { it.value }
        val clearWinner = sameSkeleton.size < 2 || sameSkeleton[0].value >= sameSkeleton[1].value * CLEAR_WINNER_RATIO
        val sameSkeletonBest = sameSkeleton.firstOrNull()?.key?.takeIf { clearWinner }

        // 2. Completions: longer words starting with the typed skeleton.
        if (key.length >= MIN_PREFIX && scored.size < max) {
            completions(key).forEach { offer(words[it], weight(it) * COMPLETION_FACTOR, Candidate.Source.DICTIONARY) }
        }
        // 3. One letter away, when little else matched.
        if (scored.size < max - 1 && key.length >= MIN_PREFIX) {
            for (edit in edits1(key)) {
                bySkeleton[edit]?.firstOrNull()?.let { offer(words[it], weight(it) * EDIT_FACTOR, Candidate.Source.DICTIONARY) }
            }
        }

        val ranked = scored.entries.sortedByDescending { it.value }.take(max - 1)
            .map { Candidate(it.key, sources.getValue(it.key)) }
        // Never correct a spelling the user has taught us.
        val autoCorrection = sameSkeletonBest?.takeIf { user?.isLearned(exact) != true && worthCorrectingTo(it, exact) }
        return Suggestions(exact, listOf(Candidate(exact, Candidate.Source.TYPED)) + ranked, known, autoCorrection)
    }

    private fun weight(index: Int): Double = scores[index].toDouble() + userBoost(words[index])

    private fun userWeight(word: String): Double = (wordIndex[word]?.let { scores[it].toDouble() } ?: 0.0) + userBoost(word)

    private fun userBoost(word: String): Double = (user?.count(word) ?: 0) * USER_BOOST

    /**
     * Autocorrect replaces the exact form with [word] only if [word] is common in its own right and much more common
     * than the exact form. The word list (from Wikipedia) contains some misspellings, such as හොද or යනව, so "the
     * exact form is a known word" cannot by itself block a correction; a rare word (ඛේමා) never replaces typing.
     */
    private fun worthCorrectingTo(word: String, exact: String): Boolean {
        val exactScore = wordIndex[exact]?.let { scores[it] } ?: 0
        if (user?.isLearned(word) == true && exactScore == 0) return true
        val score = wordIndex[word]?.let { scores[it] } ?: 0
        return score >= MIN_AUTOCORRECT_SCORE && score >= exactScore.toLong() * AUTOCORRECT_RATIO
    }

    /** Indexes of the most common words whose skeleton starts with [prefix] (excluding [prefix] itself). */
    private fun completions(prefix: String): List<Int> {
        var lo = sortedSkeletons.binarySearch(prefix).let { if (it < 0) -it - 1 else it + 1 }
        val found = ArrayList<Int>()
        var scanned = 0
        while (lo < sortedSkeletons.size && sortedSkeletons[lo].startsWith(prefix) && scanned < MAX_COMPLETION_SCAN) {
            bySkeleton[sortedSkeletons[lo]]?.firstOrNull()?.let(found::add)
            lo++
            scanned++
        }
        return found.sortedByDescending { scores[it] }.take(MAX_COMPLETIONS)
    }

    private fun learnedBySkeleton(): Map<String, List<String>> {
        val dictionary = user ?: return emptyMap()
        val cached = userIndex
        if (cached.first == dictionary.version) return cached.second
        val index = HashMap<String, MutableList<String>>()
        for (word in dictionary.learnedWords().keys) {
            for (key in SinhalaSkeleton.keys(word)) index.getOrPut(key) { ArrayList(1) }.add(word)
        }
        userIndex = dictionary.version to index
        return index
    }

    companion object {
        private const val MIN_PREFIX = 2
        private const val COMPLETION_FACTOR = 0.25
        private const val EDIT_FACTOR = 0.05
        private const val USER_BOOST = 10_000.0
        /** Each time the user typed a word after the previous word multiplies its score by about this much more. */
        private const val CONTEXT_FACTOR = 2.0
        /** About the top 10% of the Sinhala word list (measured: 10th percentile count is ~200). */
        private const val MIN_AUTOCORRECT_SCORE = 200
        /** The correction must be this many times more common than the exact form (හොද 260 vs හොඳ 7,926 is 30×). */
        private const val AUTOCORRECT_RATIO = 20L
        /** The best same-skeleton word must be this many times more common than the runner-up to be applied. */
        private const val CLEAR_WINNER_RATIO = 3.0

        // Mixed Sinhala/English (see withEnglish).
        /** English words rarer than this (subtitle count) are never treated as English in Sinhala mode. */
        private const val MIN_ENGLISH_FREQUENCY = 300
        private const val DEFAULT_BIAS = 4.0
        private const val AFTER_SINHALA_BIAS = 30.0
        private const val AFTER_ENGLISH_BIAS = 1.0
        private const val SHORT_WORD_BIAS = 5.0
        private const val MAX_COMPLETION_SCAN = 400
        private const val MAX_COMPLETIONS = 6
        private const val ALPHABET = "abcdefghijklmnoprstuvy"

        internal fun edits1(word: String): Set<String> {
            val out = HashSet<String>()
            for (i in 0..word.length) {
                if (i < word.length) out += word.removeRange(i, i + 1)
                if (i < word.length - 1) out += word.substring(0, i) + word[i + 1] + word[i] + word.substring(i + 2)
                for (c in ALPHABET) {
                    if (i < word.length) out += word.substring(0, i) + c + word.substring(i + 1)
                    out += word.substring(0, i) + c + word.substring(i)
                }
            }
            out.remove(word)
            return out
        }
    }
}
