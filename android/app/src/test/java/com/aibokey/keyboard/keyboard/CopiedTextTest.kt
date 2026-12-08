package com.aibokey.keyboard.keyboard

import com.aibokey.keyboard.keyboard.CopiedText.Clip
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CopiedTextTest {

    private fun clip(text: String?, ageMs: Long? = 5_000, sensitive: Boolean = false, label: String? = "message") =
        Clip(text, ageMs, sensitive, label)

    private fun translates(c: Clip, own: String = "si") = CopiedText.shouldTranslate(c, own, maxChars = 2000)

    @Test
    fun `a just-copied foreign message is translated`() {
        assertTrue(translates(clip("Are you coming to the meeting tomorrow?")))
        assertTrue(translates(clip("明日の会議に来ますか？")))
        assertTrue("Singlish is Latin script, so it is translated", translates(clip("machan heta enawada?")))
    }

    @Test
    fun `old, empty, huge or unknown-age clips are skipped`() {
        assertFalse(translates(clip("Hello there", ageMs = CopiedText.MAX_AGE_MS + 1)))
        assertFalse(translates(clip("Hello there", ageMs = null)))
        assertFalse(translates(clip("   ")))
        assertFalse(translates(clip(null)))
        assertFalse(translates(clip("a".repeat(2001))))
    }

    @Test
    fun `private-looking text is never sent`() {
        assertFalse("marked sensitive", translates(clip("Hello there", sensitive = true)))
        assertFalse("password-like", translates(clip("Tr0ub4dor&3")))
        assertFalse("code", translates(clip("AB12CD34")))
        assertFalse("OTP has no letters", translates(clip("482913")))
        assertFalse("link", translates(clip("https://example.com/reset?token=abc")))
        assertFalse("email", translates(clip("kasun@example.com")))
    }

    @Test
    fun `our own copies and text already in the user's language are skipped`() {
        assertFalse(translates(clip("Translated text", label = CopiedText.OWN_LABEL)))
        assertFalse(translates(clip("මම හෙට එනවා"), own = "si"))
        assertTrue(translates(clip("මම හෙට එනවා"), own = "en"))
        assertFalse(translates(clip("நான் நாளை வருவேன்"), own = "ta"))
    }

    @Test
    fun `ordinary short words still count as messages`() {
        assertTrue(translates(clip("thanks")))
        assertTrue(translates(clip("Call me at 5")))
    }
}
