package com.aibokey.keyboard.keyboard.sinhala

import com.aibokey.keyboard.keyboard.engine.DirectEngine
import com.aibokey.keyboard.keyboard.engine.SinhalaPhoneticEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SinhalaComposerTest {

    @Test
    fun `backspace undoes one keystroke at a time`() {
        val c = SinhalaComposer()
        c.type("k"); assertEquals("ක්", c.text)
        c.type("a"); assertEquals("ක", c.text)
        c.type("a"); assertEquals("කා", c.text)
        assertTrue(c.backspace()); assertEquals("ක", c.text)
        assertTrue(c.backspace()); assertEquals("ක්", c.text)
        assertTrue(c.backspace()); assertEquals("", c.text)
        assertTrue(c.isEmpty)
        assertFalse(c.backspace())
    }

    @Test
    fun `finish returns the word and clears`() {
        val c = SinhalaComposer()
        "kohomada".forEach { c.type(it.toString()) }
        assertEquals("කොහොමද", c.finish())
        assertTrue(c.isEmpty)
        assertEquals("", c.text)
    }

    @Test
    fun `phonetic engine composes letters only`() {
        val e = SinhalaPhoneticEngine()
        assertTrue(e.accepts("m"))
        assertTrue(e.accepts("T"))
        assertFalse(e.accepts(","))
        assertFalse(e.accepts("1"))
        assertFalse(e.accepts("ab"))
        "mama".forEach { e.type(it.toString()) }
        assertEquals("මම", e.composing)
        assertEquals("මම", e.finish())
        assertEquals("", e.composing)
        assertFalse(e.backspace())
    }

    @Test
    fun `a long-pressed letter is one backspace step`() {
        val e = SinhalaPhoneticEngine()
        e.type("n")
        e.typeVariant("d")
        e.type("a")
        assertEquals("න්ද", e.composing)
        assertTrue(e.backspace())
        assertEquals("න්ද්", e.composing)
        assertTrue(e.backspace())
        assertEquals("න්", e.composing)
        e.typeVariant("dhh")
        assertEquals("න්ධ්", e.composing)
        assertTrue(e.backspace())
        assertEquals("න්", e.composing)
    }

    @Test
    fun `phonetic engine reports when a word is too long`() {
        val e = SinhalaPhoneticEngine()
        repeat(SinhalaPhoneticEngine.MAX_KEYSTROKES - 1) { e.type("k") }
        assertFalse(e.isFull)
        e.type("k")
        assertTrue(e.isFull)
        e.reset()
        assertEquals("", e.composing)
    }

    @Test
    fun `direct engine never composes`() {
        assertFalse(DirectEngine.accepts("a"))
        assertFalse(DirectEngine.backspace())
        assertEquals("", DirectEngine.finish())
    }
}
