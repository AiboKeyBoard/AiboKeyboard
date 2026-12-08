package com.aibokey.keyboard.keyboard

/**
 * Helakuru-style Singlish → Sinhala Unicode transliterator.
 *
 * Keeps Latin QWERTY on screen; converts the typed Latin buffer to Sinhala.
 * Bare consonants are hal forms (`k` → ක්); `a` commits the inherent vowel (`ka` → ක).
 */
object SinglishTransliterator {

    private const val VIRAMA = '\u0DCA'
    private const val ZWJ = '\u200D'

    /** Prenasalized / multi-letter consonants (base only — vowel comes after). */
    private val specialConsonants = listOf(
        "nndh" to '\u0DB3', // ඳ
        "zdh" to '\u0DB3',  // ඳ
        "nng" to '\u0D9F',  // ඟ
        "nnd" to '\u0DAC',  // ඬ
        "zg" to '\u0D9F',   // ඟ
        "zj" to '\u0DA6',   // ඦ / ඤ family
        "zk" to '\u0DA6',   // ඤ
        "zh" to '\u0DA5',   // ඥ
        "zd" to '\u0DAC',   // ඬ
        "zq" to '\u0DB3',   // ඳ
        "chh" to '\u0DA1',  // ඡ
        "thh" to '\u0DAE',  // ථ
        "dhh" to '\u0DB0',  // ධ
    )

    /** Base consonants (no virama). Longer keys first. */
    private val consonants = listOf(
        "kh" to '\u0D9B', // ඛ
        "gh" to '\u0D9D', // ඝ
        "ch" to '\u0DA0', // ච
        "ph" to '\u0DB5', // ඵ
        "bh" to '\u0DB7', // භ
        "sh" to '\u0DC1', // ශ
        "th" to '\u0DAD', // ත
        "dh" to '\u0DAF', // ද
        "ng" to '\u0D9E', // ඞ
        "Sh" to '\u0DC2', // ෂ
        "k" to '\u0D9A',  // ක
        "g" to '\u0D9C',  // ග
        "j" to '\u0DA2',  // ජ
        "t" to '\u0DA7',  // ට
        "d" to '\u0DA9',  // ඩ
        "n" to '\u0DB1',  // න
        "p" to '\u0DB4',  // ප
        "b" to '\u0DB6',  // බ
        "m" to '\u0DB8',  // ම
        "y" to '\u0DBA',  // ය
        "r" to '\u0DBB',  // ර
        "l" to '\u0DBD',  // ල
        "v" to '\u0DC0',  // ව
        "w" to '\u0DC0',  // ව
        "s" to '\u0DC3',  // ස
        "h" to '\u0DC4',  // හ
        "f" to '\u0DC6',  // ෆ
        "q" to '\u0DAF',  // ද
        "c" to '\u0D9A',  // ක (alias)
        "N" to '\u0DAB',  // ණ
        "L" to '\u0DC5',  // ළ
        "S" to '\u0DC2',  // ෂ
        "B" to '\u0DB9',  // ඹ
        "T" to '\u0DA8',  // ඨ
        "D" to '\u0DAA',  // ඪ
        "K" to '\u0D9B',  // ඛ
        "G" to '\u0D9D',  // ඝ
    )

    private val independentVowels = listOf(
        "aee" to "ඈ",
        "aea" to "ඈ",
        "aa" to "ආ",
        "ae" to "ඇ",
        "ii" to "ඊ",
        "uu" to "ඌ",
        "ee" to "ඒ",
        "oo" to "ඕ",
        "ai" to "ඓ",
        "au" to "ඖ",
        "ou" to "ඖ",
        "Aa" to "ඈ",
        "AA" to "ඈ",
        "Ru" to "ඎ",
        "a" to "අ",
        "A" to "ඇ",
        "i" to "ඉ",
        "u" to "උ",
        "e" to "එ",
        "o" to "ඔ",
        "R" to "ඍ",
    )

    /** Dependent vowel marks. Empty string = inherent අ. */
    private val dependentVowels = listOf(
        "aee" to "ෑ",
        "aea" to "ෑ",
        "ruu" to "ෲ",
        "aa" to "ා",
        "ae" to "ැ",
        "Aa" to "ෑ",
        "AA" to "ෑ",
        "ii" to "ී",
        "uu" to "ූ",
        "ee" to "ේ",
        "oo" to "ෝ",
        "ai" to "ෛ",
        "au" to "ෞ",
        "ou" to "ෞ",
        "ru" to "ෘ",
        "a" to "",
        "A" to "ැ",
        "i" to "ි",
        "u" to "ු",
        "e" to "ෙ",
        "o" to "ො",
    )

    private val specialConsonantsSorted = specialConsonants.sortedByDescending { it.first.length }
    private val consonantsSorted = consonants.sortedByDescending { it.first.length }
    private val independentVowelsSorted = independentVowels.sortedByDescending { it.first.length }
    private val dependentVowelsSorted = dependentVowels.sortedByDescending { it.first.length }

    fun transliterate(latin: String): String {
        if (latin.isEmpty()) return ""
        val out = StringBuilder(latin.length)
        var i = 0
        while (i < latin.length) {
            val ch = latin[i]
            if (ch == 'x') {
                out.append('ං')
                i++
                continue
            }
            if (ch == 'H') {
                out.append('ඃ')
                i++
                continue
            }
            if (!ch.isLetter()) {
                out.append(ch)
                i++
                continue
            }

            val cons = longestMatch(latin, i, specialConsonantsSorted)
                ?: longestMatch(latin, i, consonantsSorted)
            if (cons != null) {
                var consumed = cons.first.length
                val base = cons.second
                var joiner: Char? = null
                val after = i + consumed
                if (after < latin.length) {
                    when {
                        latin[after] == 'r' && after + 1 < latin.length && startsWithDependentVowel(latin, after + 1) -> {
                            joiner = 'ර'
                            consumed++
                        }
                        latin[after] == 'y' && after + 1 < latin.length && startsWithDependentVowel(latin, after + 1) -> {
                            joiner = 'ය'
                            consumed++
                        }
                    }
                }
                val vowelAt = i + consumed
                val vowel = longestMatch(latin, vowelAt, dependentVowelsSorted)
                if (vowel != null) {
                    consumed += vowel.first.length
                    appendConsonant(out, base, joiner, vowel.second)
                    if (i + consumed < latin.length && latin[i + consumed] == 'x') {
                        out.append('ං')
                        consumed++
                    } else if (i + consumed < latin.length && latin[i + consumed] == 'H') {
                        out.append('ඃ')
                        consumed++
                    }
                } else {
                    appendConsonant(out, base, joiner, null)
                }
                i += consumed
                continue
            }

            val vowel = longestMatch(latin, i, independentVowelsSorted)
            if (vowel != null) {
                out.append(vowel.second)
                i += vowel.first.length
                if (i < latin.length && latin[i] == 'x') {
                    out.append('ං')
                    i++
                }
                continue
            }

            out.append(ch)
            i++
        }
        return out.toString()
    }

    private fun appendConsonant(out: StringBuilder, base: Char, joiner: Char?, mark: String?) {
        if (joiner != null) {
            out.append(base).append(VIRAMA).append(ZWJ).append(joiner)
            when (mark) {
                null -> out.append(VIRAMA)
                else -> out.append(mark)
            }
        } else if (mark == null) {
            out.append(base).append(VIRAMA)
        } else {
            out.append(base).append(mark)
        }
    }

    private fun startsWithDependentVowel(s: String, index: Int): Boolean =
        longestMatch(s, index, dependentVowelsSorted) != null

    private fun match(s: String, index: Int, token: String): Boolean {
        if (index + token.length > s.length) return false
        return s.regionMatches(index, token, 0, token.length)
    }

    private fun <T> longestMatch(s: String, index: Int, table: List<Pair<String, T>>): Pair<String, T>? {
        for ((key, value) in table) {
            if (match(s, index, key)) return key to value
        }
        return null
    }
}

/** In-progress Latin buffer while Singlish mode is composing. */
class SinglishComposer {
    private val buffer = StringBuilder()

    val latin: String get() = buffer.toString()
    val sinhala: String get() = SinglishTransliterator.transliterate(buffer.toString())
    val isEmpty: Boolean get() = buffer.isEmpty()

    fun append(latinChars: String) {
        buffer.append(latinChars)
    }

    fun deleteLast(): Boolean {
        if (buffer.isEmpty()) return false
        buffer.deleteCharAt(buffer.length - 1)
        return true
    }

    fun clear() {
        buffer.clear()
    }

    fun finish(): String {
        val text = sinhala
        buffer.clear()
        return text
    }
}
