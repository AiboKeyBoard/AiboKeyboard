package com.aibokey.keyboard.keyboard

/** Minimal view of the focused editor, implemented over InputConnection and by fakes in tests. */
interface EditableField {
    fun selectedText(): CharSequence?
    fun textBeforeCursor(n: Int): CharSequence?
    fun textAfterCursor(n: Int): CharSequence?
    fun finishComposing()
    fun beginBatchEdit()
    fun endBatchEdit()
    fun deleteSurroundingText(before: Int, after: Int)
    fun commitText(text: CharSequence)
}

/**
 * What the user asked to translate, plus the exact surrounding text at that moment so insertion can verify
 * the field has not changed (which would make a blind replacement destroy newer typing).
 */
data class SourceSnapshot(
    val text: String,
    val before: String,
    val after: String,
    val fromSelection: Boolean,
    /** True when more text exists beyond the captured window (only the captured part is translated/replaced). */
    val beforeTruncated: Boolean = false,
    val afterTruncated: Boolean = false,
)

object SourceCapture {

    /** Reads the selection, or else the text around the cursor (bounded by [maxChars] on each side). */
    fun capture(field: EditableField, maxChars: Int): SourceSnapshot? {
        val selected = field.selectedText()?.toString()
        if (!selected.isNullOrEmpty()) {
            return SourceSnapshot(text = selected, before = "", after = "", fromSelection = true)
        }
        val rawBefore = field.textBeforeCursor(maxChars)?.toString() ?: return null
        val rawAfter = field.textAfterCursor(maxChars)?.toString() ?: ""
        val before = dropLeadingLowSurrogate(rawBefore)
        val after = dropTrailingHighSurrogate(rawAfter)
        return SourceSnapshot(
            text = before + after,
            before = before,
            after = after,
            fromSelection = false,
            beforeTruncated = rawBefore.length >= maxChars,
            afterTruncated = rawAfter.length >= maxChars,
        )
    }

    fun isUnchanged(field: EditableField, snapshot: SourceSnapshot): Boolean {
        if (snapshot.fromSelection) return field.selectedText()?.toString() == snapshot.text
        val before = field.textBeforeCursor(snapshot.before.length + 1)?.toString() ?: return false
        val after = field.textAfterCursor(snapshot.after.length + 1)?.toString() ?: return false
        val beforeOk = before == snapshot.before ||
            (snapshot.beforeTruncated && before.length == snapshot.before.length + 1 && before.endsWith(snapshot.before))
        val afterOk = after == snapshot.after ||
            (snapshot.afterTruncated && after.length == snapshot.after.length + 1 && after.startsWith(snapshot.after))
        return beforeOk && afterOk
    }

    /** Replaces exactly the captured text with [replacement]. Returns false (changing nothing) if the field moved on. */
    fun replace(field: EditableField, snapshot: SourceSnapshot, replacement: String): Boolean {
        field.beginBatchEdit()
        try {
            field.finishComposing()
            if (!isUnchanged(field, snapshot)) return false
            if (!snapshot.fromSelection) {
                field.deleteSurroundingText(snapshot.before.length, snapshot.after.length)
            }
            // With a selection, commitText replaces the selected range.
            field.commitText(replacement)
            return true
        } finally {
            field.endBatchEdit()
        }
    }

    private fun dropLeadingLowSurrogate(s: String): String =
        if (s.isNotEmpty() && Character.isLowSurrogate(s[0])) s.substring(1) else s

    private fun dropTrailingHighSurrogate(s: String): String =
        if (s.isNotEmpty() && Character.isHighSurrogate(s[s.length - 1])) s.substring(0, s.length - 1) else s
}
