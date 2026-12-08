package com.aibokey.keyboard.keyboard.suggest

/**
 * Words the user has picked from the strip or typed repeatedly, with a use count. Stored only on the phone.
 * A word counts as learned (offered as a suggestion, never autocorrected away) once its count reaches [LEARNED]:
 * picking a suggestion learns it at once; a typed word needs to be typed [LEARNED] times.
 *
 * Thread-safe: the keyboard updates it on the main thread while suggesters read it in the background.
 */
class UserDictionary(private val maxWords: Int = MAX_WORDS) {

    private val counts = LinkedHashMap<String, Int>()

    /** Changes whenever the word set changes, so suggesters can cache derived indexes. */
    @Volatile
    var version: Int = 0
        private set

    @Volatile
    var isDirty: Boolean = false
        private set

    @Synchronized
    fun count(word: String): Int = counts[WordList.normalize(word)] ?: 0

    fun isLearned(word: String): Boolean = count(word) >= LEARNED

    /** A word the user typed and kept (finished with space or punctuation). */
    fun noteTyped(word: String) = bump(word, 1)

    /** A word the user chose from the suggestion strip. */
    fun notePicked(word: String) = bump(word, LEARNED)

    @Synchronized
    fun forget(word: String) {
        if (counts.remove(WordList.normalize(word)) != null) changed()
    }

    @Synchronized
    fun clear() {
        if (counts.isNotEmpty()) {
            counts.clear()
            changed()
        }
    }

    /** Learned words with their counts (a copy). */
    @Synchronized
    fun learnedWords(): Map<String, Int> = counts.filterValues { it >= LEARNED }

    /** `word<TAB>count` lines, for saving to a private file. */
    @Synchronized
    fun serialize(): String {
        isDirty = false
        return counts.entries.joinToString("\n") { "${it.key}\t${it.value}" }
    }

    @Synchronized
    private fun bump(word: String, by: Int) {
        val w = WordList.normalize(word)
        if (w.isEmpty() || w.length > MAX_WORD_LENGTH) return
        val before = counts[w] ?: 0
        counts[w] = (before + by).coerceAtMost(MAX_COUNT)
        if (counts.size > maxWords) trim()
        // The word may itself have been trimmed away.
        if ((before >= LEARNED) != ((counts[w] ?: 0) >= LEARNED)) version++
        isDirty = true
    }

    /** Drops the least-used words when the dictionary grows past its limit. */
    private fun trim() {
        val keep = counts.entries.sortedByDescending { it.value }.take(maxWords).map { it.key }.toSet()
        counts.keys.retainAll(keep)
        version++
    }

    private fun changed() {
        version++
        isDirty = true
    }

    companion object {
        const val LEARNED = 3
        const val MAX_WORDS = 5000
        private const val MAX_COUNT = 1_000_000
        private const val MAX_WORD_LENGTH = 48

        fun parse(text: String, maxWords: Int = MAX_WORDS): UserDictionary {
            val dictionary = UserDictionary(maxWords)
            synchronized(dictionary) {
                text.lineSequence().forEach { line ->
                    val tab = line.indexOf('\t')
                    if (tab <= 0) return@forEach
                    val word = WordList.normalize(line.substring(0, tab))
                    val count = line.substring(tab + 1).trim().toIntOrNull() ?: return@forEach
                    if (word.isNotEmpty() && count > 0) dictionary.counts[word] = count.coerceAtMost(MAX_COUNT)
                }
            }
            return dictionary
        }
    }
}
