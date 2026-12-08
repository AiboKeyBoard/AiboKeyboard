package com.aibokey.keyboard.keyboard.suggest

import java.text.Normalizer

/**
 * A lossy Latin "skeleton" of Sinhala text, used as the dictionary lookup key for suggestions.
 *
 * It merges exactly what chat-style Singlish merges, so `wada`, `waeDa` and the dictionary word වැඩ meet at `vada`:
 * - ද ඩ ධ ඪ → d, ත ට ථ ඨ → t, න ණ ං ඤ ඞ → n, ල ළ → l, ස ශ ෂ → s, aspirates → their plain letter;
 * - long and short vowels are the same, and ඇ / ඈ count as `a`;
 * - sannaka letters are nasal + stop (ඳ → nd), and a word containing them (or ං) is also indexed with the nasal
 *   dropped, because chat spelling often drops it (`hoda` → හොඳ);
 * - repeated letters collapse (`amma` = `ama`), hal and ZWJ add nothing.
 *
 * Typed keys are first transliterated exactly ([com.aibokey.keyboard.keyboard.sinhala.SinhalaPhonetic]) and
 * then reduced with this same function, so there is a single rule table for both sides.
 */
object SinhalaSkeleton {

    private const val HAL = '\u0DCA'

    private val consonants: Map<Char, String> = mapOf(
        'ක' to "k", 'ඛ' to "k", 'ග' to "g", 'ඝ' to "g", 'ඞ' to "n", 'ඟ' to "ng",
        'ච' to "c", 'ඡ' to "c", 'ජ' to "j", 'ඣ' to "j", 'ඤ' to "n", 'ඥ' to "gn", 'ඦ' to "nj",
        'ට' to "t", 'ඨ' to "t", 'ඩ' to "d", 'ඪ' to "d", 'ණ' to "n", 'ඬ' to "nd",
        'ත' to "t", 'ථ' to "t", 'ද' to "d", 'ධ' to "d", 'න' to "n", 'ඳ' to "nd",
        'ප' to "p", 'ඵ' to "p", 'බ' to "b", 'භ' to "b", 'ම' to "m", 'ඹ' to "mb",
        'ය' to "y", 'ර' to "r", 'ල' to "l", 'ව' to "v", 'ශ' to "s", 'ෂ' to "s", 'ස' to "s", 'හ' to "h",
        'ළ' to "l", 'ෆ' to "f",
    )

    /** Prenasalised letters whose nasal chat spelling often drops. Their skeleton starts with the nasal letter. */
    private val sannaka = setOf('ඟ', 'ඬ', 'ඳ', 'ඹ', 'ඦ')

    private val independentVowels: Map<Char, String> = mapOf(
        'අ' to "a", 'ආ' to "a", 'ඇ' to "a", 'ඈ' to "a", 'ඉ' to "i", 'ඊ' to "i", 'උ' to "u", 'ඌ' to "u",
        'ඍ' to "ru", 'ඎ' to "ru", 'ඏ' to "li", 'ඐ' to "li", 'එ' to "e", 'ඒ' to "e", 'ඓ' to "ai",
        'ඔ' to "o", 'ඕ' to "o", 'ඖ' to "au",
    )

    private val vowelSigns: Map<Char, String> = mapOf(
        'ා' to "a", 'ැ' to "a", 'ෑ' to "a", 'ි' to "i", 'ී' to "i", 'ු' to "u", 'ූ' to "u",
        'ෘ' to "ru", 'ෲ' to "ru", 'ෟ' to "li", 'ෳ' to "li", 'ෙ' to "e", 'ේ' to "e", 'ෛ' to "ai",
        'ො' to "o", 'ෝ' to "o", 'ෞ' to "au",
    )

    /** The main skeleton of [text]. */
    fun of(text: String): String = build(normalize(text), dropNasals = false)

    /**
     * All skeletons [text] is indexed under: the main one, plus variants for what chat spelling commonly does:
     * dropping the nasal of a sannaka letter or ං (හොඳ → `hoda`), and writing ඇ / ැ as `e` (කෑම → `kema`).
     */
    fun keys(text: String): List<String> {
        val nfc = normalize(text)
        val out = LinkedHashSet<String>(4)
        for (dropNasals in booleanArrayOf(false, true)) for (aeAsE in booleanArrayOf(false, true)) {
            out += build(nfc, dropNasals, aeAsE)
        }
        out.remove("")
        return out.toList()
    }

    /** ඇ / ඈ and their signs, which chat spelling writes as either `a` or `e`. */
    private val aeVowels = setOf('ඇ', 'ඈ', 'ැ', 'ෑ')

    private fun normalize(text: String) = Normalizer.normalize(text, Normalizer.Form.NFC)

    private fun build(text: String, dropNasals: Boolean, aeAsE: Boolean = false): String {
        val sb = StringBuilder(text.length + 4)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val consonant = consonants[ch]
            if (consonant != null) {
                sb.append(if (dropNasals && ch in sannaka) consonant.substring(1) else consonant)
                val next = text.getOrNull(i + 1)
                val sign = next?.let { vowelSigns[it] }
                when {
                    next == HAL -> i += 2
                    sign != null -> { sb.append(if (aeAsE && next in aeVowels) "e" else sign); i += 2 }
                    else -> { sb.append('a'); i += 1 } // inherent vowel
                }
                continue
            }
            when (ch) {
                'ං' -> if (!dropNasals) sb.append('n')
                'ඃ' -> sb.append('h')
                // ZWJ, punctuation and Latin add nothing.
                else -> independentVowels[ch]?.let { sb.append(if (aeAsE && ch in aeVowels) "e" else it) }
            }
            i++
        }
        return collapseRepeats(sb)
    }

    private fun collapseRepeats(s: CharSequence): String {
        val out = StringBuilder(s.length)
        for (c in s) if (out.isEmpty() || out[out.length - 1] != c) out.append(c)
        return out.toString()
    }
}
