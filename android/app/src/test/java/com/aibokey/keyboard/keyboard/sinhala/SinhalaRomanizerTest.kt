package com.aibokey.keyboard.keyboard.sinhala

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SinhalaRomanizerTest {

    @Test
    fun `writes everyday words the chat way`() {
        val expected = mapOf(
            "ගෙදර" to "gedara", "යනවා" to "yanawa", "කොහොමද" to "kohomada", "වැඩ" to "wada", "මම" to "mama",
            "අපි" to "api", "ඔයා" to "oya", "තියෙනවා" to "thiyenawa", "පුළුවන්" to "puluwan", "එන්න" to "enna",
            "හොඳ" to "honda", "මචං" to "machan", "ශ්‍රී" to "shri", "කෑම" to "kama", "මොකක්ද" to "mokakda",
        )
        expected.forEach { (sinhala, singlish) -> assertEquals(sinhala, singlish, SinhalaRomanizer.romanize(sinhala)) }
    }

    @Test
    fun `other characters are dropped`() {
        assertEquals("", SinhalaRomanizer.romanize("hello 123"))
        assertEquals("mama", SinhalaRomanizer.romanize("මම!"))
    }

    @Test
    fun `common alternative spellings are listed after the usual one`() {
        val hoda = SinhalaRomanizer.spellings("හොඳ")
        assertEquals("honda", hoda.first())
        assertTrue(hoda.toString(), "hoda" in hoda)
        assertTrue("kema" in SinhalaRomanizer.spellings("කෑම"))
        assertTrue("nethi" in SinhalaRomanizer.spellings("නැති"))
        assertTrue("adha" in SinhalaRomanizer.spellings("අද"))
        assertTrue("tiyenawa" in SinhalaRomanizer.spellings("තියෙනවා"))
        assertTrue("vada" in SinhalaRomanizer.spellings("වැඩ"))
    }

    @Test
    fun `words without optional letters have one spelling`() {
        assertEquals(listOf("mama"), SinhalaRomanizer.spellings("මම"))
        assertEquals(listOf("api"), SinhalaRomanizer.spellings("අපි"))
    }
}
