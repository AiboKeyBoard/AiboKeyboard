package com.aibokey.keyboard.keyboard.suggest

import java.io.BufferedReader
import java.text.Normalizer

/**
 * A dictionary: words with a frequency score (higher = more common). Loaded from `word<TAB>score` lines; blank lines
 * and lines starting with `#` are ignored, a missing score counts as 1, and duplicates keep the highest score.
 * Text is NFC-normalised so composed and decomposed Sinhala vowel signs (ො vs ෙ + ා) are the same word.
 */
class WordList private constructor(val words: Array<String>, val scores: IntArray) {

    val size: Int get() = words.size

    companion object {
        val EMPTY = WordList(emptyArray(), IntArray(0))

        fun parse(reader: BufferedReader, limit: Int = Int.MAX_VALUE): WordList {
            val merged = LinkedHashMap<String, Int>()
            reader.lineSequence().forEach { line ->
                if (merged.size >= limit) return@forEach
                if (line.isBlank() || line.startsWith("#")) return@forEach
                val tab = line.indexOf('\t')
                val word = normalize(if (tab < 0) line else line.substring(0, tab))
                if (word.isEmpty()) return@forEach
                val score = if (tab < 0) 1 else line.substring(tab + 1).trim().toIntOrNull() ?: 1
                merged[word] = maxOf(merged[word] ?: 0, score)
            }
            return of(merged)
        }

        fun of(vararg entries: Pair<String, Int>): WordList = of(entries.toMap())

        private fun of(entries: Map<String, Int>): WordList {
            val list = entries.entries.map { normalize(it.key) to it.value }
            return WordList(list.map { it.first }.toTypedArray(), list.map { it.second }.toIntArray())
        }

        fun normalize(text: String): String = Normalizer.normalize(text.trim(), Normalizer.Form.NFC)
    }
}
