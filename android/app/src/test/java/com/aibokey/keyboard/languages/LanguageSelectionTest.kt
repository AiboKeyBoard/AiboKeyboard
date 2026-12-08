package com.aibokey.keyboard.languages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageSelectionTest {

    private val all = Languages.bundled

    @Test
    fun `no favorites or recents gives one sorted list`() {
        val groups = LanguageSelection.groups(all, emptySet(), emptyList())
        assertEquals(listOf(LanguageSection.ALL), groups.map { it.section })
        val names = groups.single().languages.map { it.name }
        assertEquals(names.sorted(), names)
        assertEquals(all.size, names.size)
    }

    @Test
    fun `favorites first, then recents without duplicating favorites`() {
        val groups = LanguageSelection.groups(all, favorites = setOf("ja", "si"), recents = listOf("si", "fr", "de"))
        assertEquals(listOf(LanguageSection.FAVORITES, LanguageSection.RECENT, LanguageSection.ALL), groups.map { it.section })
        assertEquals(listOf("ja", "si"), groups[0].languages.map { it.code })
        assertEquals(listOf("fr", "de"), groups[1].languages.map { it.code })
    }

    @Test
    fun `recents that the server no longer supports are dropped`() {
        val groups = LanguageSelection.groups(all, emptySet(), recents = listOf("xx", "fr"))
        assertEquals(listOf("fr"), groups.first { it.section == LanguageSection.RECENT }.languages.map { it.code })
    }

    @Test
    fun `search matches english name, native name, code and ignores accents`() {
        fun codes(q: String) = LanguageSelection.groups(all, emptySet(), emptyList(), q)
            .firstOrNull { it.section == LanguageSection.ALL }?.languages?.map { it.code } ?: emptyList()

        assertEquals(listOf("si"), codes("sinh"))
        assertEquals(listOf("si"), codes("සිං"))
        assertEquals(listOf("ja"), codes("JA"))
        assertTrue("es" in codes("espanol"))
        assertTrue("vi" in codes("tieng"))
        assertTrue(codes("zzzz").isEmpty())
    }

    @Test
    fun `search also filters favorites`() {
        val groups = LanguageSelection.groups(all, favorites = setOf("ja", "fr"), recents = emptyList(), query = "fren")
        assertEquals(listOf("fr"), groups.first { it.section == LanguageSection.FAVORITES }.languages.map { it.code })
    }
}
