package com.aibokey.keyboard.keyboard

/**
 * Decides whether a copied piece of text should be translated automatically when the keyboard opens.
 * Copied text is sent to the translation service without a tap, so anything that looks private or is not a
 * message is skipped.
 */
object CopiedText {

    /** Only text copied this recently is treated as "just copied". */
    const val MAX_AGE_MS = 2 * 60 * 1000L

    /** ClipData label LinguaFlow uses for its own copies, so copying a translation never triggers another one. */
    const val OWN_LABEL = "LinguaFlow translation"

    data class Clip(
        val text: String?,
        /** Milliseconds since the text was copied, or null if unknown. */
        val ageMs: Long?,
        /** The copying app marked it sensitive (password managers, OTP apps). */
        val sensitive: Boolean,
        val label: CharSequence?,
    )

    /**
     * @param ownLanguage the language copied messages are translated into; text already in it is skipped.
     * @param maxChars the translation service's text limit.
     */
    fun shouldTranslate(clip: Clip, ownLanguage: String, maxChars: Int): Boolean {
        val text = clip.text?.trim() ?: return false
        if (text.isEmpty() || text.length > maxChars) return false
        if (clip.sensitive || clip.label == OWN_LABEL) return false
        if (clip.ageMs == null || clip.ageMs < 0 || clip.ageMs > MAX_AGE_MS) return false
        if (text.none { it.isLetter() }) return false
        if (looksPrivateOrNotAMessage(text)) return false
        if (isAlreadyIn(ownLanguage, text)) return false
        return true
    }

    /** A single "word" that is a link, an email address, or a mix of letters and digits (passwords, codes). */
    internal fun looksPrivateOrNotAMessage(text: String): Boolean {
        if (text.any { it.isWhitespace() }) return false
        val lower = text.lowercase()
        if ("://" in lower || lower.startsWith("www.")) return true
        if ('@' in text && '.' in text.substringAfter('@')) return true
        val hasDigit = text.any { it.isDigit() }
        val hasLetter = text.any { it.isLetter() }
        return hasDigit && hasLetter && text.length >= 6
    }

    /** True when most letters are in the script of [language] (only for languages with their own script). */
    internal fun isAlreadyIn(language: String, text: String): Boolean {
        val block = SCRIPT_BLOCKS[language] ?: return false
        val letters = text.filter { it.isLetter() }
        if (letters.isEmpty()) return false
        return letters.count { it in block } * 2 > letters.length
    }

    private val SCRIPT_BLOCKS: Map<String, CharRange> = mapOf(
        "si" to '඀'..'෿',
        "ta" to '஀'..'௿',
        "hi" to 'ऀ'..'ॿ',
        "bn" to 'ঀ'..'৿',
        "th" to '฀'..'๿',
        "ar" to '؀'..'ۿ',
        "ru" to 'Ѐ'..'ӿ',
        "ko" to '가'..'힯',
    )
}
