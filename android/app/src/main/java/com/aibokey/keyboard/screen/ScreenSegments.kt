package com.aibokey.keyboard.screen

/** One OCR text block in screen pixels. Kept free of Android types so ordering/filtering is unit-testable. */
data class OcrBlock(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerY: Int get() = (top + bottom) / 2
    val height: Int get() = bottom - top
}

data class OcrSegment(val id: String, val text: String, val block: OcrBlock, val truncated: Boolean)

data class SegmentBuildResult(
    val segments: List<OcrSegment>,
    /** Blocks dropped because the request limits were reached. */
    val droppedForLimits: Int,
)

object ScreenSegmentBuilder {

    /** Mirrors the backend defaults (MAX_SCREEN_SEGMENTS, MAX_SEGMENT_CHARS, MAX_SCREEN_TOTAL_CHARS). */
    const val MAX_SEGMENTS = 50
    const val MAX_SEGMENT_CHARS = 1000
    const val MAX_TOTAL_CHARS = 8000

    /**
     * Orders blocks top-to-bottom, then left-to-right within a visual row, drops the status bar and blocks without
     * letters (clock, counters, icons read as punctuation), and enforces request limits.
     */
    fun build(
        blocks: List<OcrBlock>,
        ignoreAboveY: Int = 0,
        maxSegments: Int = MAX_SEGMENTS,
        maxSegmentChars: Int = MAX_SEGMENT_CHARS,
        maxTotalChars: Int = MAX_TOTAL_CHARS,
    ): SegmentBuildResult {
        val useful = blocks
            .map { it.copy(text = normalize(it.text)) }
            .filter { it.bottom > ignoreAboveY && it.text.any(Character::isLetter) }

        val ordered = readingOrder(useful)
        val segments = mutableListOf<OcrSegment>()
        var total = 0
        var dropped = 0
        for (block in ordered) {
            val text = truncateCodePoints(block.text, maxSegmentChars)
            if (segments.size >= maxSegments || total + text.length > maxTotalChars) {
                dropped++
                continue
            }
            total += text.length
            segments += OcrSegment("s${segments.size}", text, block, truncated = text.length < block.text.length)
        }
        return SegmentBuildResult(segments, dropped)
    }

    private fun readingOrder(blocks: List<OcrBlock>): List<OcrBlock> {
        val rows = mutableListOf<MutableList<OcrBlock>>()
        for (block in blocks.sortedBy { it.top }) {
            val row = rows.lastOrNull()
            // Same row when the block's vertical centre falls inside the row's first block.
            if (row != null && block.centerY in row.first().top..row.first().bottom) row += block
            else rows += mutableListOf(block)
        }
        return rows.flatMap { row -> row.sortedBy { it.left } }
    }

    /** Joins OCR lines with spaces/newlines as written and trims; keeps line breaks (they matter for CJK). */
    private fun normalize(text: String): String =
        text.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

    private fun truncateCodePoints(text: String, max: Int): String {
        if (text.length <= max) return text
        var end = max
        if (Character.isLowSurrogate(text[end]) && end > 0) end--
        return text.substring(0, end)
    }
}
