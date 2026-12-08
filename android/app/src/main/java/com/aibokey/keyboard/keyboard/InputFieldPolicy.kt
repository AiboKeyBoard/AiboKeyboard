package com.aibokey.keyboard.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo

data class FieldPolicy(
    /** Password/PIN or incognito field: no translation, no network, no text capture. */
    val sensitive: Boolean,
    val multiline: Boolean,
    /** EditorInfo.IME_ACTION_* the Enter key triggers, or IME_ACTION_NONE for a newline. */
    val enterAction: Int,
    val startWithSymbols: Boolean,
    val autoCapitalize: Boolean,
    /** Word suggestions may be shown: ordinary text, not passwords, addresses or fields that opt out. */
    val allowSuggestions: Boolean = false,
    /** Typed and picked words may be remembered: never in sensitive (password or incognito) fields. */
    val allowLearning: Boolean = false,
)

object InputFieldPolicy {

    fun from(inputType: Int, imeOptions: Int): FieldPolicy {
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val passwordText = inputClass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            )
        val passwordNumber = inputClass == InputType.TYPE_CLASS_NUMBER &&
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        val incognito = imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0

        val multiline = inputClass == InputType.TYPE_CLASS_TEXT &&
            inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0
        val action = imeOptions and EditorInfo.IME_MASK_ACTION
        val noEnterAction = imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        val enterAction = when {
            noEnterAction -> EditorInfo.IME_ACTION_NONE
            action == EditorInfo.IME_ACTION_UNSPECIFIED || action == EditorInfo.IME_ACTION_NONE -> EditorInfo.IME_ACTION_NONE
            else -> action
        }

        val addressLike = variation == InputType.TYPE_TEXT_VARIATION_URI ||
            variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
        val optedOut = inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0
        val allowSuggestions = inputClass == InputType.TYPE_CLASS_TEXT && !passwordText && !addressLike && !optedOut

        return FieldPolicy(
            sensitive = passwordText || passwordNumber || incognito,
            allowSuggestions = allowSuggestions,
            allowLearning = allowSuggestions && !incognito,
            multiline = multiline,
            enterAction = enterAction,
            startWithSymbols = inputClass == InputType.TYPE_CLASS_NUMBER ||
                inputClass == InputType.TYPE_CLASS_PHONE ||
                inputClass == InputType.TYPE_CLASS_DATETIME,
            autoCapitalize = inputClass == InputType.TYPE_CLASS_TEXT && !passwordText &&
                inputType and (InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0,
        )
    }
}
