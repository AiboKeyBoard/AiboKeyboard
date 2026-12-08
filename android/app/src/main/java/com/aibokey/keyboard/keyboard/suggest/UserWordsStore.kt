package com.aibokey.keyboard.keyboard.suggest

import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * The user's learned words and word pairs, private files per language (`user_words_<language>.tsv` and
 * `user_pairs_<language>.tsv` in the app's files dir). Never backed up or sent anywhere. Saves only what changed.
 */
class UserWordsStore(private val directory: File) {

    private val dictionaries = ConcurrentHashMap<SuggestLanguage, UserDictionary>()
    private val pairs = ConcurrentHashMap<SuggestLanguage, NextWords>()

    @Synchronized
    fun get(language: SuggestLanguage): UserDictionary = dictionaries.getOrPut(language) {
        val file = file(language)
        val text = runCatching { if (file.isFile) file.readText(Charsets.UTF_8) else "" }.getOrDefault("")
        UserDictionary.parse(text)
    }

    /** The word pairs the user typed in [language] (context and next-word prediction). */
    @Synchronized
    fun pairs(language: SuggestLanguage): NextWords = pairs.getOrPut(language) {
        val file = pairsFile(language)
        NextWords.parse(runCatching { if (file.isFile) file.readText(Charsets.UTF_8) else "" }.getOrDefault(""))
    }

    /** Writes every changed dictionary and pair table. Blocking: call off the main thread. */
    @Synchronized
    fun saveChanged() {
        for ((language, dictionary) in dictionaries) {
            if (dictionary.isDirty) write(file(language), dictionary.serialize())
        }
        for ((language, model) in pairs) {
            if (model.isDirty) write(pairsFile(language), model.serialize())
        }
    }

    /** Forgets every learned word and word pair in every language, in memory and on disk. */
    @Synchronized
    fun clearAll() {
        SuggestLanguage.entries.forEach {
            get(it).clear()
            pairs(it).clear()
            file(it).delete()
            pairsFile(it).delete()
        }
        // Marks them clean: nothing left to save.
        dictionaries.values.forEach { it.serialize() }
        pairs.values.forEach { it.serialize() }
    }

    private fun write(target: File, text: String) {
        runCatching {
            directory.mkdirs()
            val temp = File(directory, target.name + ".tmp")
            temp.writeText(text, Charsets.UTF_8)
            if (!temp.renameTo(target)) {
                target.delete()
                temp.renameTo(target)
            }
        }
    }

    private fun file(language: SuggestLanguage) = File(directory, "user_words_${language.name.lowercase()}.tsv")

    private fun pairsFile(language: SuggestLanguage) = File(directory, "user_pairs_${language.name.lowercase()}.tsv")
}
