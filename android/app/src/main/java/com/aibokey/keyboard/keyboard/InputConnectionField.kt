package com.aibokey.keyboard.keyboard

import android.view.inputmethod.InputConnection

class InputConnectionField(private val ic: InputConnection) : EditableField {
    override fun selectedText(): CharSequence? = ic.getSelectedText(0)
    override fun textBeforeCursor(n: Int): CharSequence? = ic.getTextBeforeCursor(n, 0)
    override fun textAfterCursor(n: Int): CharSequence? = ic.getTextAfterCursor(n, 0)
    override fun finishComposing() { ic.finishComposingText() }
    override fun beginBatchEdit() { ic.beginBatchEdit() }
    override fun endBatchEdit() { ic.endBatchEdit() }
    override fun deleteSurroundingText(before: Int, after: Int) { ic.deleteSurroundingText(before, after) }
    override fun commitText(text: CharSequence) { ic.commitText(text, 1) }
}
