package com.aibokey.keyboard.keyboard.suggest

import java.util.Locale

/** Safety rules for gentle autocorrect: when a correction may be applied, and how a rejected word is remembered. */
object AutoCorrect {

    /**
     * Whether an English [word] may be autocorrected, given [textBefore] (the text up to the start of the word).
     * Never touches part of a URL, email, @handle, file name or number (the word is glued to the previous
     * character), or a capitalised word in the middle of a sentence (likely a name).
     */
    fun allowedForEnglish(word: String, textBefore: String): Boolean {
        if (word.isEmpty()) return false
        val glued = textBefore.lastOrNull()
        if (glued != null && !glued.isWhitespace() && glued !in "\"(“‘") return false
        val trimmed = textBefore.trimEnd()
        val sentenceStart = trimmed.isEmpty() || trimmed.last() in ".!?" || '\n' in textBefore.substring(trimmed.length)
        if (word[0].isUpperCase() && !sentenceStart) return false
        return true
    }

    /** Key for remembering that the user undid a correction of [typed] (case-insensitive). */
    fun rejectionKey(typed: String): String = typed.lowercase(Locale.ROOT)
}

/** The last automatic correction, kept so Backspace right after it can restore what was typed. */
data class LastCorrection(val original: String, val replacement: String)
