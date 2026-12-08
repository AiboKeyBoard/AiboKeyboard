package com.aibokey.keyboard.keyboard.engine

import com.aibokey.keyboard.keyboard.sinhala.SinhalaComposer
import com.aibokey.keyboard.keyboard.sinhala.SinhalaPhonetic

/**
 * How key presses become text for one input language. The keyboard service asks the active engine whether it
 * composes a key; if not, the key is committed directly exactly as before. New languages (Tamil phonetic,
 * Hindi transliteration, ...) plug in here without touching the English path.
 */
interface InputEngine {
    /** Text currently being composed (shown underlined in the editor), or "" when idle. */
    val composing: String

    /** True when this engine wants to compose [text] instead of committing it directly. */
    fun accepts(text: String): Boolean

    fun type(text: String)

    /** Steps the composition back. Returns false when nothing was composing (the editor should delete instead). */
    fun backspace(): Boolean

    /** Ends the composition and returns the text to keep ("" when idle). */
    fun finish(): String

    /** Drops the composition state without producing text (the editor already holds it, or it was discarded). */
    fun reset()
}

/** Commits every key immediately. English and the symbol pages use this. */
object DirectEngine : InputEngine {
    override val composing: String get() = ""
    override fun accepts(text: String): Boolean = false
    override fun type(text: String) = Unit
    override fun backspace(): Boolean = false
    override fun finish(): String = ""
    override fun reset() = Unit
}

/** Helakuru-style phonetic Sinhala on the QWERTY layout. */
class SinhalaPhoneticEngine : InputEngine {
    private val composer = SinhalaComposer()

    override val composing: String get() = composer.text

    /** The raw Latin keys of the current word (what suggestions are computed from). */
    val keystrokes: String get() = composer.keystrokes

    override fun accepts(text: String): Boolean =
        text.length == 1 && SinhalaPhonetic.isComposable(text[0])

    override fun type(text: String) {
        composer.type(text)
    }

    /** Types a letter picked by long-press, as one group that does not merge with the keys before it. */
    fun typeVariant(keys: String) {
        composer.type(SinhalaPhonetic.SEPARATOR + keys)
    }

    override fun backspace(): Boolean = composer.backspace()

    override fun finish(): String = composer.finish()

    override fun reset() = composer.clear()

    /** Long words are committed in pieces so a runaway composition never grows without bound. */
    val isFull: Boolean get() = composer.keystrokes.length >= MAX_KEYSTROKES

    companion object {
        const val MAX_KEYSTROKES = 48
    }
}
