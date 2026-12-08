package com.aibokey.keyboard.keyboard.suggest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoCorrectTest {

    @Test
    fun `ordinary words may be corrected`() {
        assertTrue(AutoCorrect.allowedForEnglish("teh", ""))
        assertTrue(AutoCorrect.allowedForEnglish("teh", "I saw "))
        assertTrue(AutoCorrect.allowedForEnglish("teh", "(\""))
    }

    @Test
    fun `capitalised words only at a sentence start`() {
        assertTrue(AutoCorrect.allowedForEnglish("Teh", ""))
        assertTrue(AutoCorrect.allowedForEnglish("Teh", "Done. "))
        assertTrue(AutoCorrect.allowedForEnglish("Teh", "Really? "))
        assertTrue(AutoCorrect.allowedForEnglish("Teh", "line one\n"))
        assertFalse("looks like a name", AutoCorrect.allowedForEnglish("Kasun", "I met "))
    }

    @Test
    fun `parts of addresses, handles and numbers are left alone`() {
        assertFalse(AutoCorrect.allowedForEnglish("comm", "example."))
        assertFalse(AutoCorrect.allowedForEnglish("gmial", "me@"))
        assertFalse(AutoCorrect.allowedForEnglish("kasun", "@"))
        assertFalse(AutoCorrect.allowedForEnglish("htp", "https://x/"))
        assertFalse(AutoCorrect.allowedForEnglish("km", "5"))
        assertFalse(AutoCorrect.allowedForEnglish("", ""))
    }

    @Test
    fun `rejections ignore case`() {
        assertEquals(AutoCorrect.rejectionKey("Teh"), AutoCorrect.rejectionKey("teh"))
    }
}
