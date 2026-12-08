package com.aibokey.keyboard.keyboard.suggest

import kotlin.math.min

/**
 * Where a letter was tapped, in key units on the QWERTY layout: key centres are 1 apart, rows 1 apart.
 * [letter] is the key that registered the tap; [x], [y] is the finger's position (key centre if unknown).
 */
data class Tap(val letter: Char, val x: Float, val y: Float)

/** Centres of the QWERTY letter keys in key units (the middle row is offset by half a key, as on screen). */
object QwertyGeometry {
    private val cx = FloatArray(26)
    private val cy = FloatArray(26)

    init {
        listOf("qwertyuiop" to 0.5f, "asdfghjkl" to 1.0f, "zxcvbnm" to 2.0f).forEachIndexed { row, (keys, offset) ->
            keys.forEachIndexed { col, c ->
                cx[c - 'a'] = col + offset
                cy[c - 'a'] = row.toFloat()
            }
        }
    }

    fun isLetter(c: Char) = c in 'a'..'z'
    fun centreX(c: Char) = cx[c - 'a']
    fun centreY(c: Char) = cy[c - 'a']

    /** A tap [dx], [dy] key widths away from the centre of [letter]'s key. */
    fun tap(letter: Char, dx: Float = 0f, dy: Float = 0f) = Tap(letter, centreX(letter) + dx, centreY(letter) + dy)

    /** Taps on the key centres of each letter of [word] (when real touch positions are not known). */
    fun taps(word: String): List<Tap> = word.filter(::isLetter).map { tap(it) }
}

/**
 * Finds dictionary keys that a sequence of taps most likely meant, the way mobile keyboards decode "fat finger"
 * input (Ouyang et al., "Mobile Keyboard Input Decoding with Finite-State Transducers", Google 2017):
 * - a spatial model scores each tap against each key with a Gaussian around the key centre, so a tap on a
 *   neighbouring key is a cheap substitution and a far key is expensive;
 * - a missing letter, an extra tap and two swapped letters each have a cost; a missing doubled letter (helo →
 *   hello) and a repeated tap (sooo → so, mokakkkkda) are cheap;
 * - keys are letters only, so apostrophes are optional (dont → don't).
 *
 * The search walks a compact trie of all keys with one row of an edit-distance table per depth, and stops
 * descending as soon as every cell of the row exceeds the cost limit.
 */
class TouchDecoder(keys: Array<String>) {

    /** A dictionary entry (index into the keys given to the constructor) and the typing cost to reach it. */
    data class Hit(val entry: Int, val cost: Double)

    // Trie as parallel arrays: node label, first child, next sibling, first entry, next entry (entries chained).
    private var label = CharArray(1024)
    private var firstChild = IntArray(1024) { -1 }
    private var nextSibling = IntArray(1024) { -1 }
    private var firstEntry = IntArray(1024) { -1 }
    private val nextEntry = IntArray(keys.size) { -1 }
    private var nodes = 1 // node 0 is the root

    init {
        keys.forEachIndexed { entry, key ->
            var node = 0
            for (c in key) {
                if (!QwertyGeometry.isLetter(c)) {
                    node = -1
                    break
                }
                node = child(node, c)
            }
            if (node > 0) {
                nextEntry[entry] = firstEntry[node]
                firstEntry[node] = entry
            }
        }
    }

    private fun child(parent: Int, c: Char): Int {
        var n = firstChild[parent]
        while (n >= 0) {
            if (label[n] == c) return n
            n = nextSibling[n]
        }
        if (nodes == label.size) grow()
        val created = nodes++
        label[created] = c
        firstChild[created] = -1
        firstEntry[created] = -1
        nextSibling[created] = firstChild[parent]
        firstChild[parent] = created
        return created
    }

    private fun grow() {
        val size = label.size * 2
        label = label.copyOf(size)
        firstChild = firstChild.copyOf(size).also { it.fill(-1, nodes, size) }
        nextSibling = nextSibling.copyOf(size).also { it.fill(-1, nodes, size) }
        firstEntry = firstEntry.copyOf(size).also { it.fill(-1, nodes, size) }
    }

    /**
     * Entries whose key can be typed as [taps] within [maxCost], cheapest first, at most [limit].
     * Thread-safe: all search state is local.
     */
    fun search(taps: List<Tap>, maxCost: Double, limit: Int = 30): List<Hit> {
        val n = taps.size
        if (n == 0 || n > MAX_LENGTH) return emptyList()
        // Substitution cost of tap j against each letter, from the squared distance to the key centre.
        val sub = Array(n) { j ->
            DoubleArray(26) { k ->
                val c = 'a' + k
                val dx = taps[j].x - QwertyGeometry.centreX(c)
                val dy = taps[j].y - QwertyGeometry.centreY(c)
                min((dx * dx + dy * dy) / (2 * SIGMA_SQUARED), MAX_SUBSTITUTION)
            }
        }
        // Cost of tap j being extra: cheap when it repeats the previous tap (stretched letters).
        val insert = DoubleArray(n) { j -> if (j > 0 && taps[j].letter == taps[j - 1].letter) REPEATED_TAP else EXTRA_TAP }
        val rows = Array(MAX_LENGTH + 2) { DoubleArray(n + 1) }
        for (j in 1..n) rows[0][j] = rows[0][j - 1] + insert[j - 1]

        val hits = ArrayList<Hit>()
        fun visit(node: Int, depth: Int, prevLetter: Char) {
            var c = firstChild[node]
            while (c >= 0) {
                val letter = label[c]
                val parent = rows[depth]
                val row = rows[depth + 1]
                val missing = if (letter == prevLetter) MISSING_DOUBLE else MISSING_LETTER
                row[0] = parent[0] + missing
                var best = row[0]
                for (j in 1..n) {
                    var v = parent[j - 1] + sub[j - 1][letter - 'a']
                    v = min(v, parent[j] + missing)
                    v = min(v, row[j - 1] + insert[j - 1])
                    if (j >= 2 && depth >= 1 && taps[j - 1].letter == prevLetter && taps[j - 2].letter == letter) {
                        v = min(v, rows[depth - 1][j - 2] + SWAP)
                    }
                    row[j] = v
                    if (v < best) best = v
                }
                if (best <= maxCost) {
                    if (row[n] <= maxCost) {
                        var e = firstEntry[c]
                        while (e >= 0) {
                            hits += Hit(e, row[n])
                            e = nextEntry[e]
                        }
                    }
                    if (depth + 1 <= MAX_LENGTH) visit(c, depth + 1, letter)
                }
                c = nextSibling[c]
            }
        }
        visit(0, 0, ' ')
        return hits.sortedBy { it.cost }.take(limit)
    }

    companion object {
        /** Gaussian spread of taps around a key centre, in key widths squared (a neighbour costs about 1.7). */
        const val SIGMA_SQUARED = 0.3
        const val MAX_SUBSTITUTION = 6.0
        const val MISSING_LETTER = 2.6
        const val MISSING_DOUBLE = 0.6
        const val EXTRA_TAP = 2.6
        const val REPEATED_TAP = 0.2
        const val SWAP = 1.4
        const val MAX_LENGTH = 32
    }
}
