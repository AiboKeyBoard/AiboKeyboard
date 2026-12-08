package com.aibokey.keyboard.languages

import java.text.Normalizer
import java.util.Locale

enum class LanguageSection { FAVORITES, RECENT, ALL }

data class LanguageGroup(val section: LanguageSection, val languages: List<Language>)

/** Pure ordering/search logic shared by the app's picker and the keyboard's in-IME picker. */
object LanguageSelection {

    fun groups(
        all: List<Language>,
        favorites: Set<String>,
        recents: List<String>,
        query: String = "",
    ): List<LanguageGroup> {
        val matches = if (query.isBlank()) all else all.filter { matches(it, query) }
        val byCode = matches.associateBy { it.code }
        val favoriteLangs = matches.filter { it.code in favorites }.sortedBy { it.name }
        val recentLangs = recents.mapNotNull { byCode[it] }.filter { it.code !in favorites }
        val groups = mutableListOf<LanguageGroup>()
        if (favoriteLangs.isNotEmpty()) groups += LanguageGroup(LanguageSection.FAVORITES, favoriteLangs)
        if (recentLangs.isNotEmpty()) groups += LanguageGroup(LanguageSection.RECENT, recentLangs)
        if (matches.isNotEmpty()) groups += LanguageGroup(LanguageSection.ALL, matches.sortedBy { it.name })
        return groups
    }

    fun matches(language: Language, query: String): Boolean {
        val q = fold(query.trim())
        if (q.isEmpty()) return true
        return fold(language.name).contains(q) ||
            fold(language.nativeName).contains(q) ||
            language.code.equals(query.trim(), ignoreCase = true)
    }

    private fun fold(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT)
}
