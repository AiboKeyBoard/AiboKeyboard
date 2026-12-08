package com.aibokey.keyboard.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputFieldPolicyTest {

    private val text = InputType.TYPE_CLASS_TEXT

    @Test
    fun `password variations are sensitive`() {
        listOf(
            text or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD,
        ).forEach { type ->
            assertTrue("inputType=$type", InputFieldPolicy.from(type, 0).sensitive)
        }
    }

    @Test
    fun `incognito editors are sensitive`() {
        val policy = InputFieldPolicy.from(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
        assertTrue(policy.sensitive)
    }

    @Test
    fun `ordinary text, email and plain numbers are not sensitive`() {
        assertFalse(InputFieldPolicy.from(text, 0).sensitive)
        assertFalse(InputFieldPolicy.from(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 0).sensitive)
        assertFalse(InputFieldPolicy.from(InputType.TYPE_CLASS_NUMBER, 0).sensitive)
    }

    @Test
    fun `multiline flag is detected`() {
        assertTrue(InputFieldPolicy.from(text or InputType.TYPE_TEXT_FLAG_MULTI_LINE, 0).multiline)
        assertFalse(InputFieldPolicy.from(text, 0).multiline)
    }

    @Test
    fun `enter action follows the editor unless suppressed`() {
        assertEquals(EditorInfo.IME_ACTION_SEND, InputFieldPolicy.from(text, EditorInfo.IME_ACTION_SEND).enterAction)
        assertEquals(EditorInfo.IME_ACTION_SEARCH, InputFieldPolicy.from(text, EditorInfo.IME_ACTION_SEARCH).enterAction)
        assertEquals(EditorInfo.IME_ACTION_NONE, InputFieldPolicy.from(text, EditorInfo.IME_ACTION_UNSPECIFIED).enterAction)
        assertEquals(
            EditorInfo.IME_ACTION_NONE,
            InputFieldPolicy.from(text, EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION).enterAction,
        )
    }

    @Test
    fun `numeric, phone and date fields start on symbols`() {
        assertTrue(InputFieldPolicy.from(InputType.TYPE_CLASS_NUMBER, 0).startWithSymbols)
        assertTrue(InputFieldPolicy.from(InputType.TYPE_CLASS_PHONE, 0).startWithSymbols)
        assertTrue(InputFieldPolicy.from(InputType.TYPE_CLASS_DATETIME, 0).startWithSymbols)
        assertFalse(InputFieldPolicy.from(text, 0).startWithSymbols)
    }

    @Test
    fun `auto capitalisation only when requested and never for passwords`() {
        assertTrue(InputFieldPolicy.from(text or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 0).autoCapitalize)
        assertFalse(InputFieldPolicy.from(text, 0).autoCapitalize)
        assertFalse(
            InputFieldPolicy.from(
                text or InputType.TYPE_TEXT_VARIATION_PASSWORD or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
                0,
            ).autoCapitalize,
        )
    }

    @Test
    fun `suggestions only in ordinary text fields`() {
        assertTrue(InputFieldPolicy.from(text, 0).allowSuggestions)
        assertTrue(InputFieldPolicy.from(text or InputType.TYPE_TEXT_FLAG_MULTI_LINE, 0).allowSuggestions)
        listOf(
            text or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            text or InputType.TYPE_TEXT_VARIATION_URI,
            text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            text or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            InputType.TYPE_CLASS_NUMBER,
            InputType.TYPE_CLASS_PHONE,
        ).forEach { type -> assertFalse("inputType=$type", InputFieldPolicy.from(type, 0).allowSuggestions) }
    }

    @Test
    fun `incognito shows suggestions but never learns`() {
        val policy = InputFieldPolicy.from(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
        assertTrue(policy.allowSuggestions)
        assertFalse(policy.allowLearning)
        assertTrue(InputFieldPolicy.from(text, 0).allowLearning)
        assertFalse(InputFieldPolicy.from(text or InputType.TYPE_TEXT_VARIATION_PASSWORD, 0).allowLearning)
    }
}
