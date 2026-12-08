package com.aibokey.keyboard.keyboard

/**
 * The user's recent copies, shown by the keyboard's clipboard button (as in Gboard and Samsung Keyboard).
 *
 * Kept on the phone only. Recent copies are forgotten after [RECENT_TTL_MS] (Gboard keeps them an hour); pinned ones
 * stay until the user unpins or deletes them. Copies that look private are never kept: anything the copying app
 * marked sensitive (password managers, Android 13+), one-time codes and password-like strings ([looksPrivate]).
 *
 * Not thread-safe: use it from the main thread, and write [serialize]'s result elsewhere.
 */
class ClipboardHistory private constructor(
    private val entries: MutableList<Entry>,
    /** The last system clip recorded, so reopening the keyboard does not add a deleted copy back. */
    private var lastClipKey: String?,
) {

    constructor() : this(ArrayList(), null)

    data class Entry(val text: String, val timeMs: Long, val pinned: Boolean)

    /** True when something changed since the last [serialize]. */
    var isDirty = false
        private set

    /** Recent copies, newest first, without expired ones. */
    fun recent(nowMs: Long): List<Entry> {
        prune(nowMs)
        return entries.filter { !it.pinned }.sortedByDescending { it.timeMs }
    }

    /** Pinned copies, most recently pinned first. */
    fun pinned(): List<Entry> = entries.filter { it.pinned }.sortedByDescending { it.timeMs }

    fun isEmpty(nowMs: Long): Boolean = recent(nowMs).isEmpty() && pinned().isEmpty()

    /**
     * Records a copy. [clipKey] identifies the system clip (its time and text), so the same clip seen again is
     * ignored. Returns whether the history changed.
     */
    fun add(text: String, nowMs: Long, sensitive: Boolean = false, clipKey: String? = null): Boolean {
        if (clipKey != null) {
            if (clipKey == lastClipKey) return false
            lastClipKey = clipKey
            isDirty = true
        }
        if (sensitive || text.isBlank() || text.length > MAX_CHARS || looksPrivate(text)) return false
        val existing = entries.indexOfFirst { it.text == text }
        if (existing >= 0) {
            // Copying it again moves it to the top; a pinned copy stays pinned.
            entries[existing] = entries[existing].copy(timeMs = nowMs)
        } else {
            entries += Entry(text, nowMs, pinned = false)
        }
        prune(nowMs)
        isDirty = true
        return true
    }

    fun setPinned(text: String, pinned: Boolean, nowMs: Long) {
        val i = entries.indexOfFirst { it.text == text }
        if (i < 0 || entries[i].pinned == pinned) return
        entries[i] = entries[i].copy(pinned = pinned, timeMs = nowMs)
        if (pinned) {
            // Too many pins: the oldest pin becomes a recent copy again (it expires like one).
            val pins = entries.filter { it.pinned }.sortedBy { it.timeMs }
            pins.take((pins.size - MAX_PINNED).coerceAtLeast(0)).forEach { old ->
                val at = entries.indexOf(old)
                entries[at] = old.copy(pinned = false)
            }
        }
        prune(nowMs)
        isDirty = true
    }

    fun remove(text: String) {
        if (entries.removeAll { it.text == text }) isDirty = true
    }

    /** Forgets the recent copies; pinned ones stay. */
    fun clearRecent() {
        if (entries.removeAll { !it.pinned }) isDirty = true
    }

    /** Forgets everything, pinned copies too. */
    fun clearAll() {
        if (entries.isNotEmpty()) isDirty = true
        entries.clear()
    }

    private fun prune(nowMs: Long) {
        val before = entries.size
        entries.removeAll { !it.pinned && (nowMs - it.timeMs > RECENT_TTL_MS || it.timeMs > nowMs + CLOCK_SLACK_MS) }
        val recent = entries.filter { !it.pinned }.sortedByDescending { it.timeMs }
        if (recent.size > MAX_RECENT) entries.removeAll(recent.drop(MAX_RECENT).toSet())
        if (entries.size != before) isDirty = true
    }

    /** One line per entry: `time<TAB>pinned<TAB>text`, with backslash, tab and newline escaped. */
    fun serialize(): String {
        isDirty = false
        val out = StringBuilder()
        lastClipKey?.let { out.append(KEY_PREFIX).append(escape(it)).append('\n') }
        for (e in entries) {
            out.append(e.timeMs).append('\t').append(if (e.pinned) '1' else '0').append('\t').append(escape(e.text)).append('\n')
        }
        return out.toString()
    }

    companion object {
        const val RECENT_TTL_MS = 60 * 60 * 1000L
        const val MAX_RECENT = 30
        const val MAX_PINNED = 30
        const val MAX_CHARS = 10_000
        /** A copy dated this far in the future (a clock change) is dropped rather than kept forever. */
        private const val CLOCK_SLACK_MS = 5 * 60 * 1000L
        private const val KEY_PREFIX = "#key\t"

        fun parse(text: String): ClipboardHistory {
            var key: String? = null
            val entries = ArrayList<Entry>()
            for (line in text.lineSequence()) {
                if (line.isEmpty()) continue
                if (line.startsWith(KEY_PREFIX)) {
                    key = unescape(line.removePrefix(KEY_PREFIX))
                    continue
                }
                val parts = line.split('\t', limit = 3)
                if (parts.size != 3) continue
                val time = parts[0].toLongOrNull() ?: continue
                val entryText = unescape(parts[2])
                if (entryText.isBlank() || entries.any { it.text == entryText }) continue
                entries += Entry(entryText, time, pinned = parts[1] == "1")
            }
            return ClipboardHistory(entries, key)
        }

        /**
         * A one-time code (4–8 digits) or a single password-like word: letters mixed with digits, no spaces.
         * Links and email addresses are kept: people copy them to paste elsewhere.
         */
        fun looksPrivate(text: String): Boolean {
            val t = text.trim()
            if (t.any { it.isWhitespace() }) return false
            if (t.length in 4..8 && t.all { it.isDigit() }) return true
            val lower = t.lowercase()
            if ("://" in lower || lower.startsWith("www.")) return false
            if ('@' in t && '.' in t.substringAfter('@')) return false
            return t.length >= 6 && t.any { it.isLetter() } && t.any { it.isDigit() }
        }

        private fun escape(s: String): String =
            s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")

        private fun unescape(s: String): String {
            val out = StringBuilder(s.length)
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) {
                    out.append(
                        when (s[i + 1]) {
                            't' -> '\t'
                            'n' -> '\n'
                            'r' -> '\r'
                            else -> s[i + 1]
                        },
                    )
                    i += 2
                } else {
                    out.append(c)
                    i++
                }
            }
            return out.toString()
        }
    }
}

/** The clipboard history in a private file (`clipboard_history.tsv`, excluded from backup), loaded on first use. */
class ClipboardHistoryStore(private val file: java.io.File) {

    val history: ClipboardHistory by lazy {
        ClipboardHistory.parse(runCatching { if (file.isFile) file.readText(Charsets.UTF_8) else "" }.getOrDefault(""))
    }

    /** Writes [text] (from [ClipboardHistory.serialize]). Blocking: call off the main thread. */
    @Synchronized
    fun write(text: String) {
        runCatching {
            file.parentFile?.mkdirs()
            val temp = java.io.File(file.parentFile, file.name + ".tmp")
            temp.writeText(text, Charsets.UTF_8)
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
        }
    }
}
