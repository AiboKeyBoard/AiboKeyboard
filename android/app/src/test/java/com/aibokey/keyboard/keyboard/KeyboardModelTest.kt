package com.aibokey.keyboard.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardModelTest {

    private var now = 1_000L
    private val model = KeyboardModel { now }
    private val q = Key(KeyType.CHAR, "q")

    @Test
    fun `single shift capitalises one character`() {
        model.onShift()
        assertEquals(ShiftState.ONCE, model.shift)
        assertEquals("Q", model.output(q))
        model.afterCharacter()
        assertEquals(ShiftState.OFF, model.shift)
        assertEquals("q", model.output(q))
    }

    @Test
    fun `double tap locks caps and survives characters`() {
        model.onShift()
        now += 200
        model.onShift()
        assertEquals(ShiftState.LOCKED, model.shift)
        model.afterCharacter()
        assertEquals(ShiftState.LOCKED, model.shift)
        model.onShift()
        assertEquals(ShiftState.OFF, model.shift)
    }

    @Test
    fun `slow second tap turns shift off`() {
        model.onShift()
        now += KeyboardModel.DOUBLE_TAP_MS + 1
        model.onShift()
        assertEquals(ShiftState.OFF, model.shift)
    }

    @Test
    fun `auto caps applies but never overrides caps lock`() {
        model.applyAutoCaps(true)
        assertEquals(ShiftState.ONCE, model.shift)
        model.applyAutoCaps(false)
        assertEquals(ShiftState.OFF, model.shift)

        model.onShift(); now += 100; model.onShift()
        model.applyAutoCaps(false)
        assertEquals(ShiftState.LOCKED, model.shift)
    }

    @Test
    fun `symbols and back`() {
        model.onSymbols()
        assertEquals(LayoutId.SYMBOLS, model.layoutId)
        model.onMoreSymbols()
        assertEquals(LayoutId.SYMBOLS_MORE, model.layoutId)
        model.onLetters()
        assertEquals(LayoutId.LATIN, model.layoutId)
    }

    @Test
    fun `script key cycles english, sinhala and singlish`() {
        assertEquals(Script.LATIN, model.script)
        assertEquals(LayoutId.LATIN, model.layoutId)

        model.onScriptToggle()
        assertEquals(Script.SINGLISH, model.script)
        assertEquals(LayoutId.LATIN, model.layoutId)
        assertTrue(model.singlishEnabled)

        model.onScriptToggle()
        assertEquals(Script.SINGLISH_LATIN, model.script)
        assertFalse("Singlish in English letters types directly", model.singlishEnabled)

        model.onScriptToggle()
        assertEquals(Script.LATIN, model.script)
        assertEquals(LayoutId.LATIN, model.layoutId)
    }

    @Test
    fun `the script menu can jump straight to any script`() {
        model.onSymbols()
        model.selectScript(Script.SINGLISH_LATIN)
        assertEquals(Script.SINGLISH_LATIN, model.script)
        assertEquals(LayoutId.LATIN, model.layoutId)
        assertEquals(Script.LATIN, model.nextScript)
    }

    @Test
    fun `singlish in english letters has no sinhala hints and keeps auto caps`() {
        model.selectScript(Script.SINGLISH_LATIN)
        assertNull(model.hint(Key(KeyType.CHAR, "k")))
        model.applyAutoCaps(true)
        assertEquals(ShiftState.ONCE, model.shift)
        assertEquals(KeyboardModel.SINGLISH_LATIN_LABEL, model.lettersLabel)
        assertEquals(KeyboardModel.LATIN_LABEL, model.label(Key(KeyType.SCRIPT)))
    }

    @Test
    fun `auto caps is ignored in singlish`() {
        model.onScriptToggle() // Singlish
        model.applyAutoCaps(true)
        assertEquals(ShiftState.OFF, model.shift)
    }

    @Test
    fun `reset honours numeric fields and keeps the chosen script`() {
        model.onScriptToggle() // Singlish
        model.reset(startWithSymbols = true)
        assertEquals(LayoutId.SYMBOLS, model.layoutId)
        model.reset(startWithSymbols = false)
        assertEquals(LayoutId.LATIN, model.layoutId)
        assertEquals(Script.SINGLISH, model.script)
    }

    @Test
    fun `every layout has four rows and the same bottom row`() {
        val bottomTypes = listOf(KeyType.EMOJI, KeyType.SCRIPT, KeyType.CHAR, KeyType.SPACE, KeyType.CHAR, KeyType.ENTER)
        for (id in LayoutId.entries) {
            val layout = KeyboardLayouts.layout(id)
            assertEquals(4, layout.rows.size)
            // The first key differs (symbols or letters); the rest stay put on every layout.
            assertEquals(bottomTypes, layout.rows.last().drop(1).map { it.type })
            assertTrue(layout.rows.flatten().filter { it.type == KeyType.CHAR }.all { it.output.isNotEmpty() })
        }
    }

    @Test
    fun `no row is wider than ten keys and the space bar is the widest key`() {
        for (id in LayoutId.entries) {
            val layout = KeyboardLayouts.layout(id)
            for (row in layout.rows) {
                assertTrue("$id row too wide", row.sumOf { it.width.toDouble() } <= KeyboardLayouts.ROW_UNITS + 1e-4)
            }
            assertEquals(KeyboardLayouts.ROW_UNITS.toDouble(), layout.rows.last().sumOf { it.width.toDouble() }, 1e-4)
            assertEquals(KeyType.SPACE, layout.rows.flatten().maxBy { it.width }.type)
        }
    }

    @Test
    fun `script and letters keys are labelled with the letters they lead to`() {
        val script = Key(KeyType.SCRIPT)
        val letters = Key(KeyType.LETTERS, "ABC")

        assertEquals(KeyboardModel.SINGLISH_LABEL, model.label(script))
        assertEquals(KeyboardModel.LATIN_LABEL, model.label(letters))
        assertEquals(KeyboardModel.LATIN_LABEL, model.lettersLabel)

        model.onScriptToggle() // Sinhala
        assertEquals(KeyboardModel.SINGLISH_LATIN_LABEL, model.label(script))
        assertEquals(KeyboardModel.SINGLISH_LABEL, model.label(letters))
        assertEquals(KeyboardModel.SINGLISH_LABEL, model.lettersLabel)

        // Still true from the symbols layout, where both keys are on the bottom row.
        model.onSymbols()
        assertEquals(KeyboardModel.SINGLISH_LATIN_LABEL, model.label(script))
        assertEquals(KeyboardModel.SINGLISH_LABEL, model.label(letters))
    }

    @Test
    fun `singlish shows sinhala hints on letter keys only`() {
        val k = Key(KeyType.CHAR, "k")
        assertNull(model.hint(k))
        model.onScriptToggle() // Singlish
        assertEquals("ක", model.hint(k))
        model.onShift()
        assertEquals("ඛ", model.hint(k))
        assertNull(model.hint(Key(KeyType.SPACE, " ")))
        model.selectScript(Script.LATIN)
        assertNull(model.hint(k))
    }

    @Test
    fun `top row keys type digits when held`() {
        assertEquals("1", model.digitHint(q))
        assertEquals("0", model.digitHint(Key(KeyType.CHAR, "p")))
        assertNull(model.digitHint(Key(KeyType.CHAR, "a")))
        model.onShift()
        assertEquals("1", model.digitHint(q))
        model.onSymbols()
        assertNull(model.digitHint(Key(KeyType.CHAR, "1")))
    }

    @Test
    fun `the number row adds digits above the letters and replaces the held digits`() {
        val plain = KeyboardLayouts.layout(LayoutId.LATIN)
        val withRow = KeyboardLayouts.layout(LayoutId.LATIN, numberRow = true)
        assertEquals(plain.rows.size + 1, withRow.rows.size)
        assertEquals("1234567890", withRow.rows.first().joinToString("") { it.output })
        assertEquals(plain.rows, withRow.rows.drop(1))
        assertEquals(
            "symbols already start with digits",
            KeyboardLayouts.layout(LayoutId.SYMBOLS).rows,
            KeyboardLayouts.layout(LayoutId.SYMBOLS, numberRow = true).rows,
        )

        val model = KeyboardModel()
        val q = Key(KeyType.CHAR, "q")
        model.numberRow = true
        assertNull(model.digitHint(q))
        model.numberRow = false
        assertEquals("1", model.digitHint(q))
    }
}
