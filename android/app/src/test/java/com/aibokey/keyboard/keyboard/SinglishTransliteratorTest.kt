package com.aibokey.keyboard.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SinglishTransliteratorTest {

    private fun t(latin: String) = SinglishTransliterator.transliterate(latin)

    @Test
    fun `common chat phrases`() {
        assertEquals("මම", t("mama"))
        assertEquals("හෙට", t("heta"))
        assertEquals("එනවා", t("enawaa"))
        assertEquals("අම්මා", t("ammaa"))
        assertEquals("කතා", t("kathaa"))
        assertEquals("සිංහල", t("sixhala"))
        assertEquals("කරනවා", t("karanawaa"))
    }

    @Test
    fun `bare consonant is hal form then inherent a commits`() {
        assertEquals("ක්", t("k"))
        assertEquals("ක", t("ka"))
        assertEquals("කා", t("kaa"))
        assertEquals("කි", t("ki"))
        assertEquals("කු", t("ku"))
        assertEquals("කෙ", t("ke"))
        assertEquals("කො", t("ko"))
    }

    @Test
    fun `independent vowels`() {
        assertEquals("අ", t("a"))
        assertEquals("ආ", t("aa"))
        assertEquals("ඇ", t("ae"))
        assertEquals("ඉ", t("i"))
        assertEquals("එ", t("e"))
        assertEquals("ඔ", t("o"))
    }

    @Test
    fun `dental vs retroflex`() {
        assertEquals("ට", t("ta"))
        assertEquals("ත", t("tha"))
        assertEquals("ඩ", t("da"))
        assertEquals("ද", t("dha"))
        assertEquals("ද", t("qa"))
    }

    @Test
    fun `aspirates and specials`() {
        assertEquals("ඛ", t("kha"))
        assertEquals("ච", t("cha"))
        assertEquals("ශ", t("sha"))
        assertEquals("ඟ", t("zga"))
        assertEquals("ඹ", t("Ba"))
    }

    @Test
    fun `rakaransaya and yansaya`() {
        assertEquals("ක්‍ර", t("kra"))
        assertEquals("ක්‍ය", t("kya"))
        assertEquals("ක්‍රා", t("kraa"))
    }

    @Test
    fun `composer buffers and finishes`() {
        val c = SinglishComposer()
        c.append("ma")
        assertEquals("ම", c.sinhala)
        c.append("ma")
        assertEquals("මම", c.sinhala)
        assertEquals("මම", c.finish())
        assertTrue(c.isEmpty)
    }

    @Test
    fun `composer backspace`() {
        val c = SinglishComposer()
        c.append("kaa")
        assertEquals("කා", c.sinhala)
        c.deleteLast()
        assertEquals("ක", c.sinhala)
        c.deleteLast()
        assertEquals("ක්", c.sinhala)
    }
}
