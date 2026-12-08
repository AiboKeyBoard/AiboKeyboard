package com.aibokey.keyboard.translation

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class TranslationMode(val wire: String) {
    NATURAL("natural"),
    DIRECT("direct");

    fun toggled(): TranslationMode = if (this == NATURAL) DIRECT else NATURAL

    companion object {
        fun fromWire(value: String?): TranslationMode = entries.firstOrNull { it.wire == value } ?: NATURAL
    }
}

enum class Politeness(val wire: String?) {
    DEFAULT(null),
    CASUAL("casual"),
    NEUTRAL("neutral"),
    POLITE("polite"),
}

data class TranslationRequest(
    val text: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val mode: TranslationMode,
    val politeness: Politeness = Politeness.DEFAULT,
)

data class Translation(
    val text: String,
    val sourceLanguage: String,
    val targetLanguage: String,
    val mode: TranslationMode,
    val detectedSourceLanguage: String?,
    val uncertain: Boolean,
    val provider: String,
    val requestId: String,
) {
    val isMock: Boolean get() = provider == "mock"
}

sealed interface TranslationError {
    data object Offline : TranslationError
    data object MeteredBlocked : TranslationError
    data object Timeout : TranslationError
    data object SameLanguage : TranslationError
    data object Empty : TranslationError
    data class TooLong(val maxChars: Int) : TranslationError
    data class UnsupportedPair(val code: String) : TranslationError
    data class RateLimited(val retryAfterSeconds: Int?) : TranslationError
    data object ServiceUnavailable : TranslationError
    data object NotConfigured : TranslationError
    data object Rejected : TranslationError
    data object BadResponse : TranslationError
    data object Unauthenticated : TranslationError
    data object QuotaExceeded : TranslationError
    data object FeatureRequiresPlus : TranslationError
    data class Unknown(val code: String? = null) : TranslationError

    /** Whether retrying the same request unchanged can succeed. */
    val retryable: Boolean
        get() = when (this) {
            Offline, Timeout, ServiceUnavailable, BadResponse, is RateLimited, is Unknown -> true
            else -> false
        }
}

sealed interface TranslationResult {
    data class Success(val translation: Translation) : TranslationResult
    data class Failure(val error: TranslationError) : TranslationResult
}

// ---- Wire DTOs (backend API v1) ----------------------------------------------------------------

@Serializable
data class TranslationRequestDto(
    val text: String,
    @SerialName("source_language") val sourceLanguage: String,
    @SerialName("target_language") val targetLanguage: String,
    val mode: String,
    val politeness: String? = null,
)

@Serializable
data class TranslationResponseDto(
    @SerialName("translated_text") val translatedText: String,
    @SerialName("source_language") val sourceLanguage: String,
    @SerialName("target_language") val targetLanguage: String,
    val mode: String,
    @SerialName("detected_source_language") val detectedSourceLanguage: String? = null,
    val uncertain: Boolean = false,
    val provider: String = "unknown",
    @SerialName("request_id") val requestId: String = "",
)

@Serializable
data class ErrorBodyDto(val code: String, val message: String = "", @SerialName("request_id") val requestId: String = "")

@Serializable
data class ErrorEnvelopeDto(val error: ErrorBodyDto)

@Serializable
data class LanguageDto(
    val code: String,
    val name: String,
    @SerialName("native_name") val nativeName: String = name,
    val translation: Boolean = true,
    val detection: Boolean = false,
    val quality: String = "good",
)

@Serializable
data class LanguagesResponseDto(
    val languages: List<LanguageDto>,
    @SerialName("auto_detection") val autoDetection: Boolean = false,
    val provider: String = "unknown",
)

@Serializable
data class DetectionRequestDto(val text: String)

@Serializable
data class DetectionResponseDto(val language: String, val confidence: Double? = null, val provider: String = "unknown")

@Serializable
data class ScreenSegmentDto(val id: String, val text: String)

@Serializable
data class ScreenTranslationRequestDto(
    val segments: List<ScreenSegmentDto>,
    @SerialName("source_language") val sourceLanguage: String,
    @SerialName("target_language") val targetLanguage: String,
    val mode: String,
)

@Serializable
data class ScreenSegmentResultDto(
    val id: String,
    val status: String,
    @SerialName("translated_text") val translatedText: String? = null,
    @SerialName("detected_source_language") val detectedSourceLanguage: String? = null,
    val uncertain: Boolean = false,
    @SerialName("error_code") val errorCode: String? = null,
)

@Serializable
data class ScreenTranslationResponseDto(
    val segments: List<ScreenSegmentResultDto>,
    val provider: String = "unknown",
    @SerialName("request_id") val requestId: String = "",
)

@Serializable
data class HealthDto(val status: String, @SerialName("translation_available") val translationAvailable: Boolean = false)
