package com.aibokey.keyboard.screen

import com.aibokey.keyboard.translation.DefaultTranslationRepository
import com.aibokey.keyboard.translation.NetworkCheck
import com.aibokey.keyboard.translation.ScreenSegmentDto
import com.aibokey.keyboard.translation.ScreenTranslationRequestDto
import com.aibokey.keyboard.translation.TranslationApi
import com.aibokey.keyboard.translation.TranslationError
import com.aibokey.keyboard.translation.TranslationMode
import kotlinx.coroutines.CancellationException

data class ScreenItem(
    val id: String,
    val original: String,
    val translated: String?,
    val uncertain: Boolean,
    /** Backend error code for this segment, or null when it was translated or skipped. */
    val errorCode: String?,
) {
    val failed: Boolean get() = translated == null && errorCode != null
}

data class ScreenTranslation(val items: List<ScreenItem>, val provider: String) {
    val isMock: Boolean get() = provider == "mock"
}

sealed interface ScreenTranslationResult {
    data class Success(val translation: ScreenTranslation) : ScreenTranslationResult
    data class Failure(val error: TranslationError) : ScreenTranslationResult
}

class ScreenTranslationRepository(
    private val api: TranslationApi,
    private val networkCheck: suspend () -> NetworkCheck,
) {
    suspend fun translate(
        segments: List<OcrSegment>,
        sourceLanguage: String,
        targetLanguage: String,
        mode: TranslationMode,
    ): ScreenTranslationResult {
        if (segments.isEmpty()) return ScreenTranslationResult.Failure(TranslationError.Empty)
        when (networkCheck()) {
            NetworkCheck.OFFLINE -> return ScreenTranslationResult.Failure(TranslationError.Offline)
            NetworkCheck.METERED_BLOCKED -> return ScreenTranslationResult.Failure(TranslationError.MeteredBlocked)
            NetworkCheck.OK -> Unit
        }
        return try {
            val response = api.translateScreen(
                ScreenTranslationRequestDto(
                    segments = segments.map { ScreenSegmentDto(it.id, it.text) },
                    sourceLanguage = sourceLanguage,
                    targetLanguage = targetLanguage,
                    mode = mode.wire,
                ),
            )
            val byId = response.segments.associateBy { it.id }
            val items = segments.map { segment ->
                val result = byId[segment.id]
                when (result?.status) {
                    "ok" -> ScreenItem(segment.id, segment.text, result.translatedText, result.uncertain, null)
                    "skipped" -> ScreenItem(segment.id, segment.text, null, false, null)
                    "error" -> ScreenItem(segment.id, segment.text, null, false, result.errorCode ?: "UNKNOWN")
                    // Missing from the response: report it rather than silently showing nothing.
                    else -> ScreenItem(segment.id, segment.text, null, false, "MISSING")
                }
            }
            ScreenTranslationResult.Success(ScreenTranslation(items, response.provider))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ScreenTranslationResult.Failure(DefaultTranslationRepository.mapException(e))
        }
    }
}
