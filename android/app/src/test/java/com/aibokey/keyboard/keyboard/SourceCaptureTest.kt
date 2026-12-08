package com.aibokey.keyboard.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceCaptureTest {

    /** In-memory editor with a cursor/selection, mimicking InputConnection semantics. */
    private class FakeField(text: String, var selStart: Int = text.length, var selEnd: Int = selStart) : EditableField {
        val buffer = StringBuilder(text)
        var batchDepth = 0
        var finishComposingCalls = 0
        var available = true

        override fun selectedText(): CharSequence? =
            if (selStart == selEnd) null else buffer.substring(selStart, selEnd)

        override fun textBeforeCursor(n: Int): CharSequence? =
            if (!available) null else buffer.substring(maxOf(0, selStart - n), selStart)

        override fun textAfterCursor(n: Int): CharSequence? =
            if (!available) null else buffer.substring(selEnd, minOf(buffer.length, selEnd + n))

        override fun finishComposing() { finishComposingCalls++ }
        override fun beginBatchEdit() { batchDepth++ }
        override fun endBatchEdit() { batchDepth-- }

        override fun deleteSurroundingText(before: Int, after: Int) {
            buffer.delete(selEnd, selEnd + after)
            buffer.delete(selStart - before, selStart)
            selStart -= before
            selEnd = selStart
        }

        override fun commitText(text: CharSequence) {
            buffer.replace(selStart, selEnd, text.toString())
            selStart += text.length
            selEnd = selStart
        }

        override fun toString() = buffer.toString()
    }

    @Test
    fun `captures the whole field around the cursor`() {
        val field = FakeField("hello world", selStart = 5)
        val snap = SourceCapture.capture(field, 100)!!
        assertEquals("hello world", snap.text)
        assertEquals("hello", snap.before)
        assertEquals(" world", snap.after)
        assertFalse(snap.fromSelection)
        assertFalse(snap.beforeTruncated)
    }

    @Test
    fun `selection takes priority over surrounding text`() {
        val field = FakeField("say hello now", selStart = 4, selEnd = 9)
        val snap = SourceCapture.capture(field, 100)!!
        assertEquals("hello", snap.text)
        assertTrue(snap.fromSelection)
    }

    @Test
    fun `returns null when the editor gives no text`() {
        val field = FakeField("abc").apply { available = false }
        assertNull(SourceCapture.capture(field, 100))
    }

    @Test
    fun `replace swaps exactly the captured text`() {
        val field = FakeField("oyata kohomada", selStart = 5)
        val snap = SourceCapture.capture(field, 100)!!

        assertTrue(SourceCapture.replace(field, snap, "How are you?"))

        assertEquals("How are you?", field.toString())
        assertEquals(field.buffer.length, field.selStart)
        assertEquals(0, field.batchDepth)
        assertEquals(1, field.finishComposingCalls)
    }

    @Test
    fun `replace of a selection keeps the rest of the field`() {
        val field = FakeField("say hello now", selStart = 4, selEnd = 9)
        val snap = SourceCapture.capture(field, 100)!!
        assertTrue(SourceCapture.replace(field, snap, "ආයුබෝවන්"))
        assertEquals("say ආයුබෝවන් now", field.toString())
    }

    @Test
    fun `replace refuses when the user typed after translating`() {
        val field = FakeField("hello", selStart = 5)
        val snap = SourceCapture.capture(field, 100)!!
        field.commitText(" there")

        assertFalse(SourceCapture.replace(field, snap, "x"))
        assertEquals("hello there", field.toString())
        assertEquals(0, field.batchDepth)
    }

    @Test
    fun `replace refuses when the cursor moved`() {
        val field = FakeField("hello world", selStart = 11)
        val snap = SourceCapture.capture(field, 100)!!
        field.selStart = 3
        field.selEnd = 3
        assertFalse(SourceCapture.replace(field, snap, "x"))
        assertEquals("hello world", field.toString())
    }

    @Test
    fun `replace refuses when the selection changed`() {
        val field = FakeField("say hello now", selStart = 4, selEnd = 9)
        val snap = SourceCapture.capture(field, 100)!!
        field.selEnd = 13
        assertFalse(SourceCapture.replace(field, snap, "x"))
        assertEquals("say hello now", field.toString())
    }

    @Test
    fun `truncated capture replaces only the captured window`() {
        val field = FakeField("0123456789abcdef")
        val snap = SourceCapture.capture(field, 6)!!
        assertEquals("abcdef", snap.text)
        assertTrue(snap.beforeTruncated)

        assertTrue(SourceCapture.replace(field, snap, "XY"))
        assertEquals("0123456789XY", field.toString())
    }

    @Test
    fun `truncated capture still detects edits inside the window`() {
        val field = FakeField("0123456789abcdef")
        val snap = SourceCapture.capture(field, 6)!!
        field.buffer.setCharAt(12, 'Z')
        assertFalse(SourceCapture.replace(field, snap, "XY"))
    }

    @Test
    fun `window boundary never splits a surrogate pair`() {
        // "😀" is two UTF-16 units; a 3-unit window would start on its low surrogate.
        val field = FakeField("a😀bc")
        val snap = SourceCapture.capture(field, 3)!!
        assertEquals("bc", snap.text)
        assertTrue(snap.beforeTruncated)

        assertTrue(SourceCapture.replace(field, snap, "X"))
        assertEquals("a😀X", field.toString())
    }
}
