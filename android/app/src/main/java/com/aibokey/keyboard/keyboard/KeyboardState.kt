package com.aibokey.keyboard.keyboard

import com.aibokey.keyboard.keyboard.sinhala.SinhalaPhonetic
import java.util.Locale

enum class ShiftState { OFF, ONCE, LOCKED }

/**
 * The three ways to type on the same QWERTY keys:
 * - LATIN: English, with English suggestions (Singlish words are noticed and left alone).
 * - SINGLISH: Sinhala script, typed phonetically (scheme v2): `kohomada` → කොහොමද.
 * - SINGLISH_LATIN: Singlish kept in English letters, as most people chat, with Singlish suggestions.
 */
enum class Script { LATIN, SINGLISH, SINGLISH_LATIN }

/** Pure, allocation-light keyboard mode logic (layout, shift, script). The view renders whatever this says. */
class KeyboardModel(private val clock: () -> Long = System::currentTimeMillis) {
    var script: Script = Script.LATIN
        private set
    var layoutId: LayoutId = LayoutId.LATIN
        private set
    var shift: ShiftState = ShiftState.OFF
        private set
    private var lastShiftTapAt = 0L

    /** A row of digits above the letters; then the top-row letters no longer offer digits when held. */
    var numberRow: Boolean = false

    val isLetters: Boolean get() = layoutId == LayoutId.LATIN
    val singlishEnabled: Boolean get() = script == Script.SINGLISH

    fun reset(startWithSymbols: Boolean) {
        shift = ShiftState.OFF
        layoutId = if (startWithSymbols) LayoutId.SYMBOLS else LayoutId.LATIN
    }

    fun onShift() {
        val now = clock()
        shift = when (shift) {
            ShiftState.OFF -> ShiftState.ONCE
            ShiftState.ONCE -> if (now - lastShiftTapAt <= DOUBLE_TAP_MS) ShiftState.LOCKED else ShiftState.OFF
            ShiftState.LOCKED -> ShiftState.OFF
        }
        lastShiftTapAt = now
    }

    /** Call after a character was committed; a one-shot shift releases. */
    fun afterCharacter() {
        if (shift == ShiftState.ONCE) shift = ShiftState.OFF
    }

    /** Applies editor-requested auto-capitalisation (sentence start) without overriding caps lock. */
    fun applyAutoCaps(capsRequested: Boolean) {
        if (shift == ShiftState.LOCKED || layoutId != LayoutId.LATIN) return
        // Singlish uses capitals as phonetic modifiers (A, N, L…); don't force auto-caps there.
        if (script == Script.SINGLISH) return
        shift = if (capsRequested) ShiftState.ONCE else ShiftState.OFF
    }

    fun onSymbols() { layoutId = LayoutId.SYMBOLS }
    fun onMoreSymbols() { layoutId = LayoutId.SYMBOLS_MORE }

    fun onLetters() {
        shift = ShiftState.OFF
        layoutId = LayoutId.LATIN
    }

    /** The script a tap on the script key switches to: English → Sinhala → Singlish → English. */
    val nextScript: Script
        get() = when (script) {
            Script.LATIN -> Script.SINGLISH
            Script.SINGLISH -> Script.SINGLISH_LATIN
            Script.SINGLISH_LATIN -> Script.LATIN
        }

    /** Switches to the next script (a tap on the script key). */
    fun onScriptToggle() = selectScript(nextScript)

    /** Switches to [target] (the script key's long-press menu). */
    fun selectScript(target: Script) {
        script = target
        onLetters()
    }

    fun output(key: Key): String =
        if (layoutId == LayoutId.LATIN && shift != ShiftState.OFF) key.output.uppercase(Locale.ROOT) else key.output

    /** Names the letters the user is typing with; shown on the key that leads back to them. */
    val lettersLabel: String
        get() = labelOf(script)

    fun label(key: Key): String = when (key.type) {
        KeyType.CHAR -> output(key)
        // Script key shows where the next tap goes.
        KeyType.SCRIPT -> labelOf(nextScript)
        KeyType.LETTERS -> lettersLabel
        else -> key.label
    }

    /** The digit a top-row letter key types when held (q → 1 … p → 0), shown in the key's corner. */
    fun digitHint(key: Key): String? =
        if (!numberRow && layoutId == LayoutId.LATIN && key.type == KeyType.CHAR) TOP_ROW_DIGITS[key.output.lowercase(Locale.ROOT)] else null

    /** The small Sinhala letter drawn on a QWERTY key in Singlish mode (follows shift: `t` ට, `T` ඨ). */
    fun hint(key: Key): String? =
        if (singlishEnabled && layoutId == LayoutId.LATIN && key.type == KeyType.CHAR) {
            SinhalaPhonetic.keyHint(output(key))
        } else {
            null
        }

    companion object {
        const val DOUBLE_TAP_MS = 400L
        const val LATIN_LABEL = "ABC"
        const val SINGLISH_LABEL = "සිං"
        const val SINGLISH_LATIN_LABEL = "Singlish"

        fun labelOf(script: Script): String = when (script) {
            Script.LATIN -> LATIN_LABEL
            Script.SINGLISH -> SINGLISH_LABEL
            Script.SINGLISH_LATIN -> SINGLISH_LATIN_LABEL
        }
        private val TOP_ROW_DIGITS: Map<String, String> = "qwertyuiop".mapIndexed { i, c -> c.toString() to ((i + 1) % 10).toString() }.toMap()
    }
}
