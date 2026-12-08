package com.aibokey.keyboard.keyboard

/** Pure text helpers for editing gestures. */
object TextEdits {

    /**
     * Where the last [words] words of [text] start: each step skips trailing spaces, then one word (a run of
     * non-space characters, so punctuation stays with its word). Never before 0; 0 words is the end of [text].
     */
    fun wordStart(text: String, words: Int): Int {
        var i = text.length
        repeat(words) {
            while (i > 0 && text[i - 1].isWhitespace()) i--
            while (i > 0 && !text[i - 1].isWhitespace()) i--
        }
        return i
    }
}
