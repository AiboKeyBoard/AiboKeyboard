package com.aibokey.keyboard.keyboard

enum class KeyType { CHAR, SHIFT, BACKSPACE, SPACE, ENTER, SYMBOLS, MORE_SYMBOLS, LETTERS, SCRIPT, EMOJI }

data class Key(
    val type: KeyType,
    val label: String = "",
    val output: String = label,
    val width: Float = 1f,
) {
    val isModifier: Boolean get() = type != KeyType.CHAR && type != KeyType.SPACE
}

enum class LayoutId { LATIN, SYMBOLS, SYMBOLS_MORE }

data class KeyboardLayout(val id: LayoutId, val rows: List<List<Key>>)

object KeyboardLayouts {

    /** Every row is this many key units wide, so no row squeezes the letter keys. */
    const val ROW_UNITS = 10f

    private fun chars(s: String): List<Key> = s.split(' ').filter { it.isNotEmpty() }.map { Key(KeyType.CHAR, it) }

    /**
     * The same keys in the same places on every layout. There is no separate key for switching to another
     * keyboard: that is a long press on the script key, which leaves the width to the space bar.
     */
    private fun bottomRow(modeKey: Key): List<Key> = listOf(
        modeKey,
        Key(KeyType.EMOJI),
        Key(KeyType.SCRIPT),
        Key(KeyType.CHAR, ","),
        Key(KeyType.SPACE, " ", width = 3.5f),
        Key(KeyType.CHAR, "."),
        Key(KeyType.ENTER, width = 1.25f),
    )

    private val shift = Key(KeyType.SHIFT, width = 1.5f)
    private val backspace = Key(KeyType.BACKSPACE, width = 1.5f)

    /** [numberRow] adds a row of digits above the letters (Settings → Keyboard → Number row). */
    fun layout(id: LayoutId, numberRow: Boolean = false): KeyboardLayout {
        val toSymbols = Key(KeyType.SYMBOLS, "?123", width = 1.25f)
        val toLetters = Key(KeyType.LETTERS, KeyboardModel.LATIN_LABEL, width = 1.25f)
        val rows = when (id) {
            LayoutId.LATIN -> listOfNotNull(
                chars("1 2 3 4 5 6 7 8 9 0").takeIf { numberRow },
                chars("q w e r t y u i o p"),
                chars("a s d f g h j k l"),
                listOf(shift) + chars("z x c v b n m") + backspace,
                bottomRow(toSymbols),
            )
            LayoutId.SYMBOLS -> listOf(
                chars("1 2 3 4 5 6 7 8 9 0"),
                chars("@ # $ % & - + ( ) /"),
                listOf(Key(KeyType.MORE_SYMBOLS, "=\\<", width = 1.5f)) + chars("* \" ' : ; ! ?") + backspace,
                bottomRow(toLetters),
            )
            LayoutId.SYMBOLS_MORE -> listOf(
                chars("~ ` | • √ π ÷ × ¶ ∆"),
                chars("£ € ¥ ₹ ^ ° = { } \\"),
                listOf(Key(KeyType.SYMBOLS, "?123", width = 1.5f)) + chars("© ® ™ [ ] < >") + backspace,
                bottomRow(toLetters),
            )
        }
        return KeyboardLayout(id, rows)
    }
}
