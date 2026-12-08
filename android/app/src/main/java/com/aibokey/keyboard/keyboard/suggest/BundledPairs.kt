package com.aibokey.keyboard.keyboard.suggest

import java.io.BufferedReader

/**
 * Word pairs that ship with the app (`pairs_en.tsv`, `pairs_si.tsv`), so next-word prediction and context work from
 * the first day, before the keyboard has learned anything from the user ([NextWords]). Counted from Tatoeba
 * sentences (English) and Sinhala Wikipedia by `tools/dictionary/build_pairs.py`.
 *
 * Each previous word keeps its few strongest followers and how often it was followed by anything, so a pair has a
 * probability ([probability]). [ContextPairs] combines these with the user's own pairs, which count more.
 *
 * Read-only after loading, so safe to share between threads.
 */
class BundledPairs private constructor(private val followers: Map<String, Followers>) {

    private class Followers(val total: Int, val next: Map<String, Int>, val ranked: List<String>)

    val size: Int get() = followers.values.sumOf { it.next.size }

    /** How likely [next] is after [previous] in the source text (0 if the pair is not bundled). */
    fun probability(previous: String, next: String): Double {
        val f = followers[NextWords.key(previous)] ?: return 0.0
        val count = f.next[NextWords.key(next)] ?: return 0.0
        return count.toDouble() / f.total
    }

    /** The strongest followers of [previous], in their dictionary spelling (I, Monday), most likely first. */
    fun predict(previous: String, max: Int): List<String> = followers[NextWords.key(previous)]?.ranked?.take(max).orEmpty()

    /**
     * The same pairs with every word rewritten: each previous word under all of [previousSpellings] (null or empty
     * drops it), each next word as [nextSpelling]. Pairs that end up alike add up. Used to make Singlish pairs from
     * the Sinhala ones (ගෙදර යනවා → gedara yanawa).
     */
    fun mapWords(previousSpellings: (String) -> List<String>, nextSpelling: (String) -> String?): BundledPairs {
        val counts = HashMap<String, HashMap<String, Int>>()
        val totals = HashMap<String, Int>()
        val spellings = HashMap<String, String>()
        for ((previous, f) in followers) {
            val keys = previousSpellings(previous).map(NextWords::key).filter { it.isNotEmpty() }.distinct()
            if (keys.isEmpty()) continue
            val mapped = f.ranked.mapNotNull { word ->
                val spelled = nextSpelling(word)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                spellings.putIfAbsent(NextWords.key(spelled), spelled)
                NextWords.key(spelled) to (f.next[NextWords.key(word)] ?: 0)
            }
            for (key in keys) {
                totals.merge(key, f.total, Int::plus)
                val into = counts.getOrPut(key) { HashMap() }
                mapped.forEach { (next, count) -> into.merge(next, count, Int::plus) }
            }
        }
        return BundledPairs(counts.mapValues { (key, next) -> followersOf(totals.getValue(key), next, spellings) })
    }

    companion object {
        val EMPTY = BundledPairs(emptyMap())

        /** The marker the builder writes in place of a next word, on the line holding the previous word's total. */
        private const val TOTAL = "*"

        /** Reads `previous<TAB>next<TAB>count` lines and `previous<TAB>*<TAB>total` lines; bad lines are skipped. */
        fun parse(reader: BufferedReader): BundledPairs {
            val counts = HashMap<String, HashMap<String, Int>>()
            val totals = HashMap<String, Int>()
            val spellings = HashMap<String, String>()
            reader.forEachLine { line ->
                val parts = line.split('\t')
                if (parts.size != 3) return@forEachLine
                val previous = NextWords.key(parts[0])
                val count = parts[2].trim().toIntOrNull()?.takeIf { it > 0 } ?: return@forEachLine
                if (previous.isEmpty()) return@forEachLine
                if (parts[1] == TOTAL) {
                    totals[previous] = count
                    return@forEachLine
                }
                val spelled = WordList.normalize(parts[1].trim())
                val next = NextWords.key(spelled)
                if (next.isEmpty()) return@forEachLine
                spellings.putIfAbsent(next, spelled)
                counts.getOrPut(previous) { HashMap() }.merge(next, count, Int::plus)
            }
            return BundledPairs(
                counts.mapValues { (previous, next) ->
                    // A missing total (hand-edited file) falls back to the kept followers' sum.
                    followersOf(maxOf(totals[previous] ?: 0, next.values.sum()), next, spellings)
                },
            )
        }

        private fun followersOf(total: Int, next: Map<String, Int>, spellings: Map<String, String>): Followers {
            val ranked = next.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .map { spellings[it.key] ?: it.key }
            return Followers(maxOf(total, next.values.sum()).coerceAtLeast(1), next, ranked)
        }
    }
}

/**
 * The context model the suggesters use: the user's own pairs ([NextWords]) plus the bundled ones ([BundledPairs]).
 * The user's habits count more: a bundled pair is worth at most [BUNDLED_WEIGHT] uses, scaled by its probability,
 * while each time the user typed a pair counts one.
 */
class ContextPairs(private val user: NextWords?, private val bundled: BundledPairs?) {

    /** How strongly [next] follows [previous]: user count plus the bundled pair's weighted probability. */
    fun strength(previous: String, next: String): Double {
        val own = user?.count(previous, next) ?: 0
        val shipped = bundled?.probability(previous, next) ?: 0.0
        return own + BUNDLED_WEIGHT * shipped
    }

    /**
     * Next words after [previous], strongest first: the user's habits (typed at least twice) and the bundled
     * followers, merged and ranked by [strength]. Words keep the user's or the dictionary's spelling.
     */
    fun predict(previous: String, max: Int): List<String> {
        if (max <= 0) return emptyList()
        val candidates = LinkedHashMap<String, String>()
        user?.predict(previous, max)?.forEach { candidates.putIfAbsent(NextWords.key(it), it) }
        bundled?.predict(previous, max)?.forEach { candidates[NextWords.key(it)] = it }
        return candidates.entries
            .sortedWith(compareByDescending<Map.Entry<String, String>> { strength(previous, it.value) }.thenBy { it.key })
            .take(max).map { it.value }
    }

    companion object {
        /** A bundled pair that always follows its word counts like a pair the user typed this many times. */
        const val BUNDLED_WEIGHT = 4.0

        /** Null when there are no pairs at all, so suggesters can skip context. */
        fun of(user: NextWords?, bundled: BundledPairs?): ContextPairs? =
            if (user == null && bundled == null) null else ContextPairs(user, bundled)
    }
}
