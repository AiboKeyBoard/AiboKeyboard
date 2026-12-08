package com.aibokey.keyboard.keyboard.suggest

import com.aibokey.keyboard.keyboard.sinhala.SinhalaPhonetic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SinhalaSkeletonTest {

    /** True when typing [keys] finds [word] by skeleton (the lookup the suggester does). */
    private fun reaches(keys: String, word: String): Boolean =
        SinhalaSkeleton.of(SinhalaPhonetic.transliterate(keys)) in SinhalaSkeleton.keys(word)

    @Test
    fun `chat spellings reach the intended word`() {
        val pairs = listOf(
            "wada" to "වැඩ", // ඩ and ැ typed as d and a
            "oya" to "ඔයා", // long vowel dropped
            "lanka" to "ලංකා", // ං typed as n
            "sinhala" to "සිංහල",
            "hoda" to "හොඳ", // sannaka nasal dropped
            "honda" to "හොඳ",
            "guna" to "ගුණ", // ණ typed as n
            "budda" to "බුද්ධ", // aspirate dropped
            "ganga" to "ගඟ",
            "kohomada" to "කොහොමද",
            "kohomadha" to "කොහොමද", // Helakuru style
            "mokada" to "මොකද",
            "amma" to "අම්මා",
            "thaththa" to "තාත්තා",
            "sadaha" to "සඳහා",
            "nangi" to "නංගී",
            "machan" to "මචං",
            "yaluwa" to "යාලුවා",
            "kaema" to "කෑම",
            "pilibanda" to "පිළිබඳ",
            "shrii" to "ශ්‍රී",
            "vishvasaya" to "විශ්වාසය",
        )
        val failures = pairs.filterNot { (keys, word) -> reaches(keys, word) }.map { (keys, word) ->
            "$keys → ${SinhalaSkeleton.of(SinhalaPhonetic.transliterate(keys))} not in ${SinhalaSkeleton.keys(word)} ($word)"
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `different words stay apart`() {
        assertFalse(reaches("kara", "කන්ද"))
        assertFalse(reaches("mama", "මාමා".replace("ා", "ී")))
        assertFalse(reaches("eka", "ඉක"))
    }

    @Test
    fun `skeleton details`() {
        assertEquals("sri", SinhalaSkeleton.of("ශ්‍රී"))
        assertEquals("vada", SinhalaSkeleton.of("වැඩ"))
        assertEquals(listOf("honda", "hoda"), SinhalaSkeleton.keys("හොඳ"))
        // ඇ / ැ are also indexed as "e", because chat spelling writes them both ways (kema → කෑම).
        assertEquals(listOf("vada", "veda"), SinhalaSkeleton.keys("වැඩ"))
        assertEquals(listOf("kama", "kema"), SinhalaSkeleton.keys("කෑම"))
        // Decomposed vowel signs (ෙ + ා) equal the composed ො.
        assertEquals(SinhalaSkeleton.of("කො"), SinhalaSkeleton.of("කො"))
        assertEquals("", SinhalaSkeleton.of("hello, 123"))
    }
}
