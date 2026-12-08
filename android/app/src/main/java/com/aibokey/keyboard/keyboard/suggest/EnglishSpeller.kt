package com.aibokey.keyboard.keyboard.suggest

import java.util.Locale
import kotlin.math.ln

/**
 * English spell check, autocorrect and completion, decoded the way mobile keyboards do it (see [TouchDecoder]):
 * every candidate is scored as typing cost (where the taps landed, missing/extra/swapped letters) plus how rare the
 * word is, and the typed word itself is scored too. The typed word is only replaced when the best candidate clearly
 * beats it, with an extra margin when the typed word is already a real word ("tea" never becomes "the").
 *
 * Context: a candidate gets a bonus for how often the user typed it after the previous word ([NextWords]), the
 * personalised bigram of AOSP LatinIME and Gboard, and for how often it follows that word in the bundled pairs
 * ([BundledPairs]). The same bonus drives next-word prediction ([predict]).
 *
 * The word list is SCOWL scored by how often each word occurs in film and TV subtitles (see dictionary-sources.md),
 * so frequencies reflect conversation. The user's capitalisation is kept (`Teh` → `The`, `HELO` → `HELLO`).
 */
class EnglishSpeller(
    words: WordList,
    private val user: UserDictionary? = null,
    private val pairs: NextWords? = null,
    /** Fixed English spellings (i → I, cant → can't). Off for other Latin-letter languages such as Singlish. */
    private val fixes: Map<String, String> = FIXES,
    /** Word pairs shipped with the app, so context and prediction work before anything is learned. */
    bundled: BundledPairs? = null,
) : WordSuggester {

    private val context = ContextPairs.of(pairs, bundled)

    private val score: Map<String, Int> = HashMap<String, Int>(words.size * 2).apply {
        words.words.forEachIndexed { i, w -> merge(w.lowercase(Locale.ROOT), words.scores[i]) { a, b -> maxOf(a, b) } }
    }
    private val sorted: Array<String> = score.keys.toTypedArray().also { it.sort() }
    private val maxFrequency: Double = (score.values.maxOrNull() ?: 1).toDouble().coerceAtLeast(1.0)

    /** Sum of all frequencies, so callers can turn a frequency into a probability (used for language detection). */
    val totalFrequency: Long = score.values.sumOf { it.toLong() }.coerceAtLeast(1)

    /** Decoder entries are the dictionary words; their keys are the letters only (apostrophes and hyphens dropped). */
    private val entries: Array<String> = sorted
    private val decoder = TouchDecoder(Array(entries.size) { keyOf(entries[it]) })

    /** How often [word] occurs (0 if unknown), counting the user's learned words. */
    fun frequency(word: String): Int {
        val lower = word.lowercase(Locale.ROOT)
        return (score[lower] ?: 0) + (user?.count(lower) ?: 0) * USER_FREQUENCY
    }

    override fun suggest(typed: String, max: Int, taps: List<Tap>?, before: String): Suggestions {
        val lower = typed.lowercase(Locale.ROOT)
        val known = isKnown(lower)
        val typedCandidate = Candidate(typed, Candidate.Source.TYPED)
        val key = keyOf(lower)
        if (typed.isEmpty() || max <= 1 || !lower.all { it in 'a'..'z' || it == '\'' } || key.isEmpty()) {
            return Suggestions(typed, listOf(typedCandidate), known, null)
        }
        // Real touch positions when they match the word; otherwise assume each key was hit in the centre.
        val decodeTaps = taps?.takeIf { t -> t.size == key.length && t.indices.all { t[it].letter == key[it] } }
            ?: QwertyGeometry.taps(key)

        // Score = typing cost + LM_WEIGHT × (rarity − context). Lower is better.
        val previous = NextWords.previousWord(before)
        fun lm(word: String): Double = LM_WEIGHT * (rarity(word) - context(previous, word))
        val scored = HashMap<String, Double>()
        fun offer(word: String, value: Double) {
            if (word == lower) return
            if (value < (scored[word] ?: Double.POSITIVE_INFINITY)) scored[word] = value
        }
        val corrections = HashMap<String, Double>()
        val typingCost = HashMap<String, Double>()
        val maxCost = (MAX_COST_BASE + MAX_COST_PER_TAP * key.length).coerceAtMost(MAX_COST_CAP)
        for (hit in decoder.search(decodeTaps, maxCost, limit = SEARCH_LIMIT)) {
            val word = entries[hit.entry]
            val total = hit.cost + lm(word)
            offer(word, total)
            if (word != lower && total < (corrections[word] ?: Double.POSITIVE_INFINITY)) {
                corrections[word] = total
                typingCost[word] = hit.cost
            }
        }
        if (lower.length >= MIN_PREFIX) {
            completions(lower).forEach { offer(it, COMPLETION_COST + lm(it)) }
        }

        // The typed word competes too: as a known word with its own rarity, or as an unknown word.
        val literal = if (known) lm(lower) else LM_WEIGHT * (ln(maxFrequency) + UNKNOWN_EXTRA)
        // Corrections that are safe to apply at Space; the others are only offered on the strip.
        val best = corrections.filter { safeToCorrect(key, keyOf(it.key), typingCost[it.key] ?: 0.0) }.minByOrNull { it.value }
        val margin = AUTOCORRECT_MARGIN + if (known) VALID_WORD_MARGIN else 0.0
        var autoCorrection = best?.takeIf { lower.length >= MIN_AUTOCORRECT_LENGTH && it.value + margin < literal }
            ?.key?.let { matchCase(typed, it) }

        // The word Space would put in comes first after the typed word, so the bold one is always next to it.
        val bestKey = best?.key?.takeIf { autoCorrection != null }
        var ranked = scored.entries.sortedWith(compareBy<Map.Entry<String, Double>> { it.key != bestKey }.thenBy { it.value })
            .take(max - 1).map {
                Candidate(matchCase(typed, it.key), if (score.containsKey(it.key)) Candidate.Source.DICTIONARY else Candidate.Source.LEARNED)
            }
        // Fixed spellings word statistics get wrong: "i" → "I", and real words almost never meant in chat
        // (cant → can't, wont → won't).
        fixes[lower]?.let { fix ->
            val fixed = matchCase(typed, fix)
            if (fixed != typed) {
                ranked = (listOf(Candidate(fixed, Candidate.Source.DICTIONARY)) + ranked.filter { it.text != fixed }).take(max - 1)
                autoCorrection = fixed
            }
        }
        return Suggestions(typed, listOf(typedCandidate) + ranked, known, autoCorrection)
    }

    override fun predict(before: String, max: Int): Suggestions {
        val previous = NextWords.previousWord(before) ?: return Suggestions("", emptyList(), false, null)
        // Pairs are stored in lower case; "i" and "im" get their fixed spelling back. There is no prediction at the
        // start of a sentence ("Thanks. " has no previous word), so nothing needs a capital otherwise.
        val predicted = context?.predict(previous, max).orEmpty().map { fixes[it] ?: it }.distinct()
        return Suggestions("", predicted.map { Candidate(it, Candidate.Source.PREDICTED) }, false, null)
    }

    /** Bonus (in rarity units) for [word] following [previous]: grows with the log of how often it did. */
    private fun context(previous: String?, word: String): Double {
        if (previous == null || context == null) return 0.0
        val strength = context.strength(previous, word)
        return if (strength <= 0.0) 0.0 else CONTEXT_WEIGHT * ln(1.0 + strength)
    }

    fun isKnown(word: String): Boolean = score.containsKey(word) || user?.isLearned(word) == true

    /** Negative log relative frequency: 0 for the most common word, larger for rarer ones. */
    private fun rarity(word: String): Double {
        val f = frequency(word).toDouble()
        return if (f <= 0) ln(maxFrequency) + UNKNOWN_EXTRA else ln(maxFrequency / f).coerceAtLeast(0.0)
    }

    private fun completions(prefix: String): List<String> {
        var i = sorted.binarySearch(prefix).let { if (it < 0) -it - 1 else it + 1 }
        val found = ArrayList<String>()
        while (i < sorted.size && sorted[i].startsWith(prefix) && found.size < MAX_COMPLETION_SCAN) {
            found += sorted[i]
            i++
        }
        val learned = user?.learnedWords()?.keys?.filter { it.startsWith(prefix) && it != prefix }.orEmpty()
        return (found + learned).distinct().sortedBy(::rarity).take(MAX_COMPLETIONS)
    }

    companion object {
        private const val MIN_PREFIX = 2
        private const val MIN_AUTOCORRECT_LENGTH = 2
        private const val MAX_COMPLETION_SCAN = 500
        private const val MAX_COMPLETIONS = 6
        private const val SEARCH_LIMIT = 40
        /** A learned word counts like a word heard this many times per use. */
        private const val USER_FREQUENCY = 50_000

        // Decoder limits: allow about one mistake per two or three letters.
        private const val MAX_COST_BASE = 1.8
        private const val MAX_COST_PER_TAP = 0.9
        private const val MAX_COST_CAP = 7.5

        /** How much word rarity counts against typing cost. */
        const val LM_WEIGHT = 0.6
        /** How much one doubling of a word pair's count is worth, in rarity units (natural log of frequency). */
        private const val CONTEXT_WEIGHT = 1.5
        /** Extra rarity for words not in the dictionary at all. */
        private const val UNKNOWN_EXTRA = 3.0
        /** Completions (typing continues past what was entered) rank behind corrections of similar likelihood. */
        private const val COMPLETION_COST = 1.5
        /** The best correction must beat the typed word by this much... */
        private const val AUTOCORRECT_MARGIN = 1.0
        /** ...and by this much more when the typed word is itself a real word. */
        private const val VALID_WORD_MARGIN = 2.5

        /** A word of up to this many letters is only corrected for one slip (teh → the), not two (msg → may). */
        private const val SHORT_WORD = 3
        private const val SHORT_WORD_MAX_COST = 2.0

        /**
         * Whether replacing the typed letters [typed] with [correction] at Space is safe. People rarely drop or add a
         * first letter, so a correction must start the same way (meating is not eating, seperate is not desperate):
         * the same first letter, the first two letters swapped (hte → the), or the first key missed for its neighbour (eest
         * → west, same length). Short words allow one slip only (msg and plz stay as typed).
         */
        internal fun safeToCorrect(typed: String, correction: String, typingCost: Double): Boolean {
            if (typed.isEmpty() || correction.isEmpty()) return false
            val a = typed[0]
            val b = correction[0]
            val sameStart = a == b ||
                (typed.length > 1 && correction.length > 1 && a == correction[1] && typed[1] == b) ||
                (typed.length == correction.length && typed.length > 1 && typed[1] == correction[1] && neighbours(a, b))
            if (!sameStart) return false
            return typed.length > SHORT_WORD || typingCost <= SHORT_WORD_MAX_COST
        }

        /** Keys next to each other on QWERTY (centres at most about one key apart, diagonals included). */
        private fun neighbours(a: Char, b: Char): Boolean {
            if (!QwertyGeometry.isLetter(a) || !QwertyGeometry.isLetter(b)) return false
            val dx = QwertyGeometry.centreX(a) - QwertyGeometry.centreX(b)
            val dy = QwertyGeometry.centreY(a) - QwertyGeometry.centreY(b)
            return dx * dx + dy * dy <= NEIGHBOUR_DISTANCE_SQUARED
        }

        private const val NEIGHBOUR_DISTANCE_SQUARED = 1.3f

        /** Lower-case letters only: apostrophes and hyphens are optional when typing. */
        fun keyOf(word: String): String = word.lowercase(Locale.ROOT).filter { it in 'a'..'z' }

        val FIXES: Map<String, String> = mapOf(
            "i" to "I", "im" to "I'm", "i'm" to "I'm", "ive" to "I've", "i've" to "I've", "i'll" to "I'll", "i'd" to "I'd",
            "cant" to "can't", "wont" to "won't",
            // Common misspellings the decoder reads as another word (happend → happens, alot → all).
            "happend" to "happened", "alot" to "a lot",
        )

        /** Applies the capitalisation pattern of [typed] to [word]. */
        fun matchCase(typed: String, word: String): String = when {
            typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } -> word.uppercase(Locale.ROOT)
            typed.firstOrNull()?.isUpperCase() == true -> word.replaceFirstChar { it.titlecase(Locale.ROOT) }
            else -> word
        }
    }
}
