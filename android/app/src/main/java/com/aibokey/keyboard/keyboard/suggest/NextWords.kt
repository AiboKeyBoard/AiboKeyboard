package com.aibokey.keyboard.keyboard.suggest

import java.util.Locale

/**
 * Word pairs the user has typed ("good" → "morning"), with a use count: the keyboard's context model. It does two jobs,
 * as in AOSP LatinIME's user history dictionary and Gboard's personalised language model:
 *
 * - **Next-word prediction**: after a finished word, the words that most often followed it are offered ([predict]).
 * - **Context for corrections**: a candidate that often follows the previous word ranks higher ([count]), so the same
 *   typing gives different suggestions in different sentences.
 *
 * Learned only on the phone, never in password or private fields. Counts decay: when the table grows past its limit,
 * every count is halved and pairs that drop to zero are forgotten, so old habits fade and new ones win.
 *
 * Thread-safe: the keyboard records pairs on the main thread while suggesters read them in the background.
 */
class NextWords(private val maxPairs: Int = MAX_PAIRS) {

    /** previous word → (next word → count). Both words are [key]-normalised (NFC, lower case). */
    private val pairs = HashMap<String, HashMap<String, Int>>()
    private var size = 0

    @Volatile
    var isDirty: Boolean = false
        private set

    /** Records that [next] was typed after [previous]. Ignores empty or overlong words. */
    @Synchronized
    fun note(previous: String, next: String) {
        val p = key(previous)
        val n = key(next)
        if (p.isEmpty() || n.isEmpty() || p.length > MAX_WORD_LENGTH || n.length > MAX_WORD_LENGTH) return
        val followers = pairs.getOrPut(p) { HashMap() }
        val before = followers[n]
        followers[n] = ((before ?: 0) + 1).coerceAtMost(MAX_COUNT)
        if (before == null) size++
        if (size > maxPairs) decay()
        isDirty = true
    }

    /** How often [next] followed [previous] (0 if never). */
    @Synchronized
    fun count(previous: String, next: String): Int {
        return pairs[key(previous)]?.get(key(next)) ?: 0
    }

    /**
     * The words that most often followed [previous] (in lower case), most frequent first, typed at least
     * [MIN_PREDICT_COUNT] times.
     */
    @Synchronized
    fun predict(previous: String, max: Int): List<String> {
        val followers = pairs[key(previous)] ?: return emptyList()
        return followers.entries.filter { it.value >= MIN_PREDICT_COUNT }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(max).map { it.key }
    }

    @Synchronized
    fun clear() {
        if (pairs.isNotEmpty()) {
            pairs.clear()
            size = 0
            isDirty = true
        }
    }

    /** `previous<TAB>next<TAB>count` lines, for saving to a private file. */
    @Synchronized
    fun serialize(): String {
        isDirty = false
        return buildString {
            for ((previous, followers) in pairs) {
                for ((next, count) in followers) append(previous).append('\t').append(next).append('\t').append(count).append('\n')
            }
        }
    }

    /** Halves every count and drops pairs that reach zero, until the table fits again. */
    private fun decay() {
        while (size > maxPairs) {
            val emptied = ArrayList<String>()
            for ((previous, followers) in pairs) {
                val it = followers.entries.iterator()
                while (it.hasNext()) {
                    val e = it.next()
                    e.setValue(e.value / 2)
                    if (e.value == 0) {
                        it.remove()
                        size--
                    }
                }
                if (followers.isEmpty()) emptied += previous
            }
            emptied.forEach { pairs.remove(it) }
        }
    }

    companion object {
        const val MAX_PAIRS = 20_000
        /** A pair is predicted after it was typed this many times (one-offs are not habits). */
        const val MIN_PREDICT_COUNT = 2
        private const val MAX_COUNT = 1_000_000
        private const val MAX_WORD_LENGTH = 48

        /** Words are matched without case ("The" and "the" lead to the same next words). */
        fun key(word: String): String = WordList.normalize(word).lowercase(Locale.ROOT)

        /**
         * The word just before the cursor in [before] when it is a finished word followed by whitespace, else null.
         * Sentence punctuation in between ("Thanks. ") means there is no previous word to predict from.
         */
        fun previousWord(before: String): String? {
            if (before.isEmpty() || !before.last().isWhitespace()) return null
            val trimmed = before.trimEnd()
            val word = trimmed.takeLastWhile { it.isLetterOrDigit() || it == '\'' || it.isSinhalaMark() }
            if (word.isEmpty() || word.length != trimmed.takeLastWhile { !it.isWhitespace() }.length) return null
            return word.takeIf { w -> w.any { it.isLetter() } }
        }

        fun parse(text: String, maxPairs: Int = MAX_PAIRS): NextWords {
            val model = NextWords(maxPairs)
            synchronized(model) {
                text.lineSequence().forEach { line ->
                    val parts = line.split('\t')
                    if (parts.size != 3) return@forEach
                    val previous = key(parts[0])
                    val next = key(parts[1])
                    val count = parts[2].trim().toIntOrNull() ?: return@forEach
                    if (previous.isEmpty() || next.isEmpty() || count <= 0) return@forEach
                    val followers = model.pairs.getOrPut(previous) { HashMap() }
                    if (followers.put(next, count.coerceAtMost(MAX_COUNT)) == null) model.size++
                }
                if (model.size > maxPairs) model.decay()
                model.isDirty = false
            }
            return model
        }

        /** Sinhala vowel signs, virama and ZWJ are part of a word even though they are not letters. */
        private fun Char.isSinhalaMark(): Boolean = this in '඀'..'෿' || this == '‍'
    }
}
