package com.aibokey.keyboard.keyboard.sinhala

/**
 * Deterministic, offline Sinhala phonetic transliteration: Latin keystrokes → Sinhala Unicode (scheme v2).
 *
 * The scheme, the research behind it and examples are in docs/sinhala-phonetic-spec.md and
 * docs/sinhala-typing-research.md. In short:
 * - Helakuru-compatible keys where they agree with measured letter frequencies: `th` ත, `dh` ද, `dhh` ධ,
 *   `thh` ථ, `S` ෂ, `B` ඹ, `X` ඞ, and `z` + letter for the sannaka letters (`zg` ඟ, `zD` ඬ, `zj` ඦ ...).
 * - Frequency-driven defaults: `d` is ද (5.7× more common than ඩ, which is `D`) and `nd` is ඳ.
 *   `ng` and `mb` stay plain clusters (න්ග, ම්බ) because those are more common than ඟ and ඹ.
 * - Consonants match longest-first and are case-sensitive where a capital means another letter
 *   (t ට / T ඨ, n න / N ණ, l ල / L ළ ...). Other capitals mean the lowercase letter.
 * - A consonant with no vowel after it gets hal kirima (ක්). `a` is the inherent vowel (ක), other vowels become
 *   pili (කා, කි ...). A vowel that does not follow a consonant is an independent vowel (අ, ආ ...).
 * - After a consonant, `r` gives rakaransaya (ක්‍ර) and `y` yansaya (ක්‍ය) with ZWJ (not after ර or ය), except that
 *   `ru` / `ruu` give the vowel signs ෘ / ෲ (`kru` කෘ): rakaransaya + u does not occur in real text.
 * - ර before a consonant stays plain (ර්ම): real text never writes repaya with ZWJ.
 * - `x` adds anusvara (ං), `H` adds visarga (ඃ). Anything else (digits, punctuation) is copied unchanged.
 */
object SinhalaPhonetic {

    const val HAL = "\u0DCA"
    const val ZWJ = "\u200D"

    /**
     * Internal boundary between keystroke groups (never typed by the user). A letter picked by long-press is typed
     * as SEPARATOR + its keys, so it never merges with the keys before it (`n` + picked ද stays න්ද, not ඳ).
     */
    const val SEPARATOR = '\u001F'
    private const val ANUSVARA = "\u0D82"
    private const val VISARGA = "\u0D83"
    private const val RA = "ර"
    private const val YA = "ය"
    private const val SIGN_R = "\u0DD8" // ෘ
    private const val SIGN_RR = "\u0DF2" // ෲ

    private class Vowel(val independent: String, val sign: String)

    /** Keys are matched longest-first. `a` has an empty sign: it is the consonant's inherent vowel. */
    private val vowels: Map<String, Vowel> = linkedMapOf(
        "aae" to Vowel("ඈ", "ෑ"),
        "Aa" to Vowel("ඈ", "ෑ"),
        "AA" to Vowel("ඈ", "ෑ"),
        "aa" to Vowel("ආ", "ා"),
        "ae" to Vowel("ඇ", "ැ"),
        "ai" to Vowel("ඓ", "ෛ"),
        "au" to Vowel("ඖ", "ෞ"),
        "ou" to Vowel("ඖ", "ෞ"),
        "ii" to Vowel("ඊ", "ී"),
        "ee" to Vowel("ඒ", "ේ"),
        "uu" to Vowel("ඌ", "ූ"),
        "oo" to Vowel("ඕ", "ෝ"),
        "RR" to Vowel("ඎ", SIGN_RR),
        "Ru" to Vowel("ඎ", SIGN_RR),
        "a" to Vowel("අ", ""),
        "A" to Vowel("ඇ", "ැ"),
        "i" to Vowel("ඉ", "ි"),
        "I" to Vowel("ඊ", "ී"),
        "u" to Vowel("උ", "ු"),
        "U" to Vowel("ඌ", "ූ"),
        "e" to Vowel("එ", "ෙ"),
        "E" to Vowel("ඒ", "ේ"),
        "o" to Vowel("ඔ", "ො"),
        "O" to Vowel("ඕ", "ෝ"),
        "R" to Vowel("ඍ", SIGN_R),
    )

    /** Each entry is one consonant, or a short cluster written with hal between its letters. */
    private val consonants: Map<String, List<String>> = linkedMapOf(
        // Clusters next to the sannaka ඳ (`nd`): න්ද and න්ධ.
        "ndhh" to listOf("න", "ධ"),
        "ndh" to listOf("න", "ද"),
        "nnd" to listOf("න", "ද"),
        // Sannaka and rare letters: z + base letter (Helakuru style).
        "zdh" to listOf("ඳ"),
        "zd" to listOf("ඳ"),
        "zq" to listOf("ඳ"),
        "zD" to listOf("ඬ"),
        "zg" to listOf("ඟ"),
        "zj" to listOf("ඦ"),
        "zb" to listOf("ඹ"),
        "zn" to listOf("ඤ"),
        "zk" to listOf("ඤ"),
        "zh" to listOf("ඥ"),
        "jn" to listOf("ඥ"),
        // Aspirates: base + h (Helakuru `thh` / `dhh` for ථ / ධ because `th` / `dh` are ත / ද).
        "chh" to listOf("ඡ"),
        "thh" to listOf("ථ"),
        "dhh" to listOf("ධ"),
        "kh" to listOf("ඛ"),
        "gh" to listOf("ඝ"),
        "ch" to listOf("ච"),
        "jh" to listOf("ඣ"),
        "th" to listOf("ත"),
        "Th" to listOf("ථ"),
        "dh" to listOf("ද"),
        "Dh" to listOf("ඪ"),
        "ph" to listOf("ඵ"),
        "bh" to listOf("භ"),
        "sh" to listOf("ශ"),
        "Sh" to listOf("ෂ"),
        "nd" to listOf("ඳ"),
        "k" to listOf("ක"),
        "K" to listOf("ඛ"),
        "g" to listOf("ග"),
        "G" to listOf("ඝ"),
        "X" to listOf("ඞ"),
        "c" to listOf("ච"),
        "C" to listOf("ඡ"),
        "j" to listOf("ජ"),
        "J" to listOf("ඣ"),
        "t" to listOf("ට"),
        "T" to listOf("ඨ"),
        // d is ද: 5.7× more common than ඩ in measured text, and the chat habit ("kohomada").
        "d" to listOf("ද"),
        "q" to listOf("ද"),
        "D" to listOf("ඩ"),
        "n" to listOf("න"),
        "N" to listOf("ණ"),
        "p" to listOf("ප"),
        "P" to listOf("ඵ"),
        "b" to listOf("බ"),
        "B" to listOf("ඹ"),
        "m" to listOf("ම"),
        "y" to listOf("ය"),
        "r" to listOf("ර"),
        "l" to listOf("ල"),
        "L" to listOf("ළ"),
        "v" to listOf("ව"),
        "w" to listOf("ව"),
        "s" to listOf("ස"),
        "S" to listOf("ෂ"),
        "h" to listOf("හ"),
        "f" to listOf("ෆ"),
    )

    private val maxKeyLength = (vowels.keys + consonants.keys).maxOf { it.length }

    /** True for keystrokes the phonetic composer handles (ASCII letters). Everything else ends the word. */
    fun isComposable(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z'

    /** Capitals that start a key of their own (T ඨ, N ණ, Sh ෂ ...). Other capitals mean the lowercase letter. */
    private val meaningfulCapitals: Set<Char> =
        (vowels.keys + consonants.keys).map { it[0] }.filter { it.isUpperCase() }.toSet() + 'H'

    fun transliterate(input: String): String {
        val raw = String(CharArray(input.length) { i ->
            val c = input[i]
            if (c in 'A'..'Z' && c !in meaningfulCapitals) c.lowercaseChar() else c
        })
        val out = StringBuilder(raw.length * 2)
        // The last written consonant, while it still waits for a vowel (no hal written yet).
        var pending: String? = null
        var i = 0
        while (i < raw.length) {
            if (raw[i] == SEPARATOR) {
                i++
                continue
            }
            // After a consonant, `ru` / `ruu` are the vowel signs ෘ / ෲ (Helakuru: kru → කෘ).
            if (pending != null && pending != RA && raw.startsWith("ru", i)) {
                val long = raw.startsWith("ruu", i)
                out.append(if (long) SIGN_RR else SIGN_R)
                pending = null
                i += if (long) 3 else 2
                continue
            }
            val vowelKey = longestMatch(raw, i, vowels.keys)
            val consonantKey = longestMatch(raw, i, consonants.keys)
            when {
                // A vowel key wins only if it is at least as long as a consonant match at the same position.
                vowelKey != null && (consonantKey == null || vowelKey.length >= consonantKey.length) -> {
                    val vowel = vowels.getValue(vowelKey)
                    if (pending != null) out.append(vowel.sign) else out.append(vowel.independent)
                    pending = null
                    i += vowelKey.length
                }
                consonantKey != null -> {
                    val letters = consonants.getValue(consonantKey)
                    for (letter in letters) {
                        val previous = pending
                        when {
                            previous == null -> out.append(letter)
                            // Rakaransaya / yansaya: C + hal + ZWJ + ර/ය (not after ර/ය themselves).
                            letters.size == 1 && (letter == RA || letter == YA) && previous != RA && previous != YA ->
                                out.append(HAL).append(ZWJ).append(letter)
                            else -> out.append(HAL).append(letter)
                        }
                        pending = letter
                    }
                    i += consonantKey.length
                }
                raw[i] == 'x' -> {
                    // Anusvara after a bare consonant implies its inherent vowel (කං).
                    out.append(ANUSVARA)
                    pending = null
                    i++
                }
                raw[i] == 'H' -> {
                    out.append(VISARGA)
                    pending = null
                    i++
                }
                else -> {
                    if (pending != null) out.append(HAL)
                    pending = null
                    out.append(raw[i])
                    i++
                }
            }
        }
        if (pending != null) out.append(HAL)
        return out.toString()
    }

    private fun longestMatch(raw: String, start: Int, keys: Set<String>): String? {
        val maxLen = minOf(maxKeyLength, raw.length - start)
        for (len in maxLen downTo 1) {
            val candidate = raw.substring(start, start + len)
            if (candidate in keys) return candidate
        }
        return null
    }

    /**
     * The Sinhala letter shown as a hint on a QWERTY key in phonetic mode: the consonant itself (without hal),
     * the independent vowel, or ං / ඃ. Null when the key has no Sinhala meaning on its own.
     */
    fun keyHint(letter: String): String? {
        if (letter.length != 1) return null
        consonants[letter]?.let { return it.single() }
        vowels[letter]?.let { return it.independent }
        if (letter == "x") return ANUSVARA
        if (letter == "H") return VISARGA
        val lower = letter.lowercase()
        if (lower != letter) return keyHint(lower)
        return null
    }

    /** Long-press letters for each QWERTY key in phonetic mode, as key sequences (the first is the key's own letter). */
    private val variantKeys: Map<Char, List<String>> = mapOf(
        'a' to listOf("a", "aa", "A", "Aa"),
        'b' to listOf("b", "bh", "B"),
        'c' to listOf("c", "C"),
        'd' to listOf("d", "D", "dhh", "Dh", "nd", "zD"),
        'e' to listOf("e", "ee"),
        'g' to listOf("g", "G", "zg"),
        'h' to listOf("h", "H"),
        'i' to listOf("i", "ii"),
        'j' to listOf("j", "J", "zj"),
        'k' to listOf("k", "K"),
        'l' to listOf("l", "L"),
        'm' to listOf("m", "B"),
        'n' to listOf("n", "N", "zn", "zh", "X", "x"),
        'o' to listOf("o", "oo", "au"),
        'p' to listOf("p", "P"),
        'r' to listOf("r", "R"),
        's' to listOf("s", "sh", "S"),
        't' to listOf("t", "th", "T", "thh"),
        'u' to listOf("u", "uu"),
    )

    /** The key sequences offered when [letter]'s key is held, or an empty list. */
    fun variants(letter: String): List<String> {
        val c = letter.singleOrNull()?.lowercaseChar() ?: return emptyList()
        return variantKeys[c].orEmpty()
    }

    /** What a key sequence looks like on its own: the letter without hal kirima (`d` → ද, `nd` → ඳ, `aa` → ආ). */
    fun display(keys: String): String = transliterate(keys).removeSuffix(HAL)
}
