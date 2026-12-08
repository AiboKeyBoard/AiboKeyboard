package com.aibokey.keyboard.keyboard.sinhala

/**
 * Writes a Sinhala word the way people type it in Singlish chat: ගෙදර → gedara, යනවා → yanawa, කොහොමද → kohomada,
 * වැඩ → wada. This is the reverse of phonetic typing, but in the loose everyday style (long vowels written short,
 * aspirated and plain letters alike), not scheme v2's exact keys.
 *
 * Chat spelling is not fixed, so [spellings] also gives the common alternatives: හොඳ is "honda" or "hoda",
 * කෑම "kama" or "kema", අද "ada" or "adha", තියෙනවා "thiyenawa" or "tiyenawa", වැඩ "wada" or "vada".
 *
 * Used to turn the Sinhala dictionary into Singlish words for suggestions, so no Singlish word list has to be
 * written by hand.
 */
object SinhalaRomanizer {

    private const val VIRAMA = '්'
    private const val ZWJ = '‍'

    // Spelling choices people make differently; each is a bit in a style. The plain style (0) is the most common.
    /** ඇ / ැ / ෑ written "e" (nethi, kema) instead of "a" (nathi, kama). */
    private const val AE_AS_E = 1
    /** ද / ධ written "dh" (adha) instead of "d". */
    private const val D_AS_DH = 2
    /** ත / ථ written "t" (tiyenawa) instead of "th". */
    private const val TH_AS_T = 4
    /** ඳ ඬ ඟ ඹ without their nasal (hoda, kada, aga, aba) instead of with it (honda). */
    private const val NO_NASAL = 8
    /** ව written "v" (vada) instead of "w". */
    private const val W_AS_V = 16
    private const val ALL_STYLES = 32

    private val consonants: Map<Char, String> = mapOf(
        'ක' to "k", 'ඛ' to "k", 'ග' to "g", 'ඝ' to "g", 'ඞ' to "ng", 'ඟ' to "ng",
        'ච' to "ch", 'ඡ' to "ch", 'ජ' to "j", 'ඣ' to "j", 'ඤ' to "ny", 'ඥ' to "gn", 'ඦ' to "nj",
        'ට' to "t", 'ඨ' to "t", 'ඩ' to "d", 'ඪ' to "d", 'ණ' to "n", 'ඬ' to "nd",
        'ත' to "th", 'ථ' to "th", 'ද' to "d", 'ධ' to "d", 'න' to "n", 'ඳ' to "nd",
        'ප' to "p", 'ඵ' to "p", 'බ' to "b", 'භ' to "b", 'ම' to "m", 'ඹ' to "mb",
        'ය' to "y", 'ර' to "r", 'ල' to "l", 'ව' to "w",
        'ශ' to "sh", 'ෂ' to "sh", 'ස' to "s", 'හ' to "h", 'ළ' to "l", 'ෆ' to "f",
    )

    private val vowels: Map<Char, String> = mapOf(
        'අ' to "a", 'ආ' to "a", 'ඇ' to "a", 'ඈ' to "a", 'ඉ' to "i", 'ඊ' to "i", 'උ' to "u", 'ඌ' to "u",
        'ඍ' to "ru", 'ඎ' to "ru", 'එ' to "e", 'ඒ' to "e", 'ඓ' to "ai", 'ඔ' to "o", 'ඕ' to "o", 'ඖ' to "au",
    )

    /** Vowel signs (pili) after a consonant. */
    private val signs: Map<Char, String> = mapOf(
        'ා' to "a", 'ැ' to "a", 'ෑ' to "a", 'ි' to "i", 'ී' to "i", 'ු' to "u", 'ූ' to "u", 'ෘ' to "ru", 'ෲ' to "ru",
        'ෙ' to "e", 'ේ' to "e", 'ෛ' to "ai", 'ො' to "o", 'ෝ' to "o", 'ෞ' to "au",
    )

    private val aeLetters = setOf('ඇ', 'ඈ', 'ැ', 'ෑ')
    private val dLetters = setOf('ද', 'ධ')
    private val thLetters = setOf('ත', 'ථ')
    private val nasalLetters = mapOf('ඳ' to "d", 'ඬ' to "d", 'ඟ' to "g", 'ඹ' to "b")

    /** The usual Singlish spelling of [word], or "" if it has no Sinhala letters. Other characters are dropped. */
    fun romanize(word: String): String = romanize(word, 0)

    /**
     * Every common Singlish spelling of [word], the usual one first, without duplicates. Only the choices the word
     * actually contains multiply, so most words have one to four spellings.
     */
    fun spellings(word: String): List<String> {
        val used = styleBits(word)
        val out = LinkedHashSet<String>()
        for (style in 0 until ALL_STYLES) {
            if (style and used.inv() != 0) continue
            val spelling = romanize(word, style)
            if (spelling.isNotEmpty()) out += spelling
        }
        return out.toList()
    }

    /** The style bits that change how [word] is written. */
    private fun styleBits(word: String): Int {
        var bits = 0
        for (c in word) {
            when (c) {
                in aeLetters -> bits = bits or AE_AS_E
                in dLetters -> bits = bits or D_AS_DH
                in thLetters -> bits = bits or TH_AS_T
                in nasalLetters -> bits = bits or NO_NASAL
                'ව' -> bits = bits or W_AS_V
            }
        }
        return bits
    }

    private fun romanize(word: String, style: Int): String {
        val out = StringBuilder(word.length * 2)
        // A consonant carries an "a" unless a vowel sign or virama follows it.
        var inherent = false
        for (c in word) {
            val sign = signs[c]
            when {
                sign != null -> {
                    out.append(if (c in aeLetters && style and AE_AS_E != 0) "e" else sign)
                    inherent = false
                }
                c == VIRAMA -> inherent = false
                c == ZWJ -> Unit
                else -> {
                    if (inherent) out.append('a')
                    inherent = false
                    val consonant = consonants[c]
                    when {
                        consonant != null -> {
                            out.append(styled(c, consonant, style))
                            inherent = true
                        }
                        vowels[c] != null -> out.append(if (c in aeLetters && style and AE_AS_E != 0) "e" else vowels[c])
                        c == 'ං' -> out.append('n')
                        c == 'ඃ' -> out.append('h')
                    }
                }
            }
        }
        if (inherent) out.append('a')
        return out.toString()
    }

    private fun styled(c: Char, plain: String, style: Int): String = when {
        c in dLetters && style and D_AS_DH != 0 -> "dh"
        c in thLetters && style and TH_AS_T != 0 -> "t"
        c in nasalLetters && style and NO_NASAL != 0 -> nasalLetters.getValue(c)
        c == 'ව' && style and W_AS_V != 0 -> "v"
        else -> plain
    }
}
