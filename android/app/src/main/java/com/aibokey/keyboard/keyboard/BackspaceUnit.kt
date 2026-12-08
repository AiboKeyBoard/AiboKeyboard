package com.aibokey.keyboard.keyboard

import java.text.BreakIterator

/** How much text one press of backspace removes. */
object BackspaceUnit {

    /** Chars of text before the cursor that are enough to see the longest emoji sequence whole. */
    const val LOOKBEHIND_CHARS = 32

    /**
     * Number of UTF-16 chars to delete from the end of [text]: one code point, except that an emoji built from
     * several code points (flag, skin tone, variation selector, ZWJ sequence) is removed whole, so half an emoji
     * is never left behind.
     *
     * Other combining sequences are deliberately not treated as one unit: in Sinhala, backspace removes the
     * vowel sign and keeps the consonant.
     */
    fun length(text: CharSequence): Int {
        if (text.isEmpty()) return 0
        val last = Character.codePointBefore(text, text.length)
        val single = Character.charCount(last)
        if (!isEmojiPart(last)) return single
        val window = if (text.length > LOOKBEHIND_CHARS) text.subSequence(text.length - LOOKBEHIND_CHARS, text.length) else text
        return maxOf(single, lastClusterLength(window))
    }

    /** Length of the emoji ending [text] when it is more than one code point, otherwise 0. */
    fun emojiSequenceLength(text: CharSequence): Int {
        if (text.isEmpty()) return 0
        val length = length(text)
        return if (length > Character.charCount(Character.codePointBefore(text, text.length))) length else 0
    }

    /** Pictographs, flag letters and skin tones, plus the selectors and tags that only occur inside emoji. */
    private fun isEmojiPart(codePoint: Int): Boolean =
        codePoint in 0x1F000..0x1FAFF || codePoint == 0xFE0F || codePoint == 0x20E3 || codePoint in 0xE0020..0xE007F

    private fun lastClusterLength(text: CharSequence): Int {
        val breaks = BreakIterator.getCharacterInstance()
        breaks.setText(text.toString())
        val end = breaks.last()
        val start = breaks.previous()
        return if (start == BreakIterator.DONE) end else end - start
    }
}
