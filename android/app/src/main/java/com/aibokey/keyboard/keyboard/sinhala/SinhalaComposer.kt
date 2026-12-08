package com.aibokey.keyboard.keyboard.sinhala

/**
 * The word being typed in Sinhala phonetic mode. It keeps the raw Latin keystrokes, so backspace undoes one
 * keystroke (`kaa` → `ka` → `k`) instead of deleting a piece of a Sinhala letter.
 */
class SinhalaComposer {
    /** Keystroke groups: one per key press, or one per letter picked by long-press. */
    private val groups = ArrayList<String>()
    private val raw = StringBuilder()

    val keystrokes: String get() = raw.toString()
    val isEmpty: Boolean get() = groups.isEmpty()

    /** The Sinhala text for the keystrokes so far ("" when nothing is being composed). */
    var text: String = ""
        private set

    /** Adds one keystroke group (a key press, or SEPARATOR + keys for a long-pressed letter). */
    fun type(keys: String) {
        if (keys.isEmpty()) return
        groups += keys
        raw.append(keys)
        text = SinhalaPhonetic.transliterate(raw.toString())
    }

    /** Removes the last keystroke group. Returns false when there was nothing to remove. */
    fun backspace(): Boolean {
        if (groups.isEmpty()) return false
        val last = groups.removeAt(groups.size - 1)
        raw.setLength(raw.length - last.length)
        text = if (raw.isEmpty()) "" else SinhalaPhonetic.transliterate(raw.toString())
        return true
    }

    /** Ends the word: returns its Sinhala text and clears the composer. */
    fun finish(): String {
        val result = text
        clear()
        return result
    }

    fun clear() {
        groups.clear()
        raw.setLength(0)
        text = ""
    }
}
