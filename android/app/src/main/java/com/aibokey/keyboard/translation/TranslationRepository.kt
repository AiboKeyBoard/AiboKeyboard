package com.aibokey.keyboard.translation

import com.aibokey.keyboard.languages.Languages
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.io.InterruptedIOException

enum class NetworkCheck { OK, OFFLINE, METERED_BLOCKED }

interface TranslationRepository {
    suspend fun translate(request: TranslationRequest): TranslationResult
}

class DefaultTranslationRepository(
    private val api: TranslationApi,
    private val networkCheck: suspend () -> NetworkCheck,
    private val maxChars: Int = MAX_TEXT_CHARS,
) : TranslationRepository {

    override suspend fun translate(request: TranslationRequest): TranslationResult {
        validate(request)?.let { return TranslationResult.Failure(it) }
        when (networkCheck()) {
            NetworkCheck.OFFLINE -> return TranslationResult.Failure(TranslationError.Offline)
            NetworkCheck.METERED_BLOCKED -> return TranslationResult.Failure(TranslationError.MeteredBlocked)
            NetworkCheck.OK -> Unit
        }
        return try {
            val dto = api.translate(
                TranslationRequestDto(
                    text = request.text,
                    sourceLanguage = request.sourceLanguage,
                    targetLanguage = request.targetLanguage,
                    mode = request.mode.wire,
                    politeness = request.politeness.wire,
                ),
            )
            if (dto.translatedText.isBlank()) {
                TranslationResult.Failure(TranslationError.BadResponse)
            } else {
                TranslationResult.Success(
                    Translation(
                        text = dto.translatedText,
                        sourceLanguage = dto.sourceLanguage,
                        targetLanguage = dto.targetLanguage,
                        mode = TranslationMode.fromWire(dto.mode),
                        detectedSourceLanguage = dto.detectedSourceLanguage,
                        uncertain = dto.uncertain,
                        provider = dto.provider,
                        requestId = dto.requestId,
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            TranslationResult.Failure(mapException(e))
        }
    }

    private fun validate(request: TranslationRequest): TranslationError? = when {
        request.text.isBlank() -> TranslationError.Empty
        request.text.length > maxChars -> TranslationError.TooLong(maxChars)
        request.sourceLanguage != Languages.AUTO && request.sourceLanguage == request.targetLanguage ->
            TranslationError.SameLanguage
        else -> null
    }

    companion object {
        const val MAX_TEXT_CHARS = 2000

        fun mapException(e: Exception): TranslationError = when (e) {
            is HttpException -> mapHttp(e)
            // SocketTimeoutException extends InterruptedIOException.
            is InterruptedIOException -> TranslationError.Timeout
            // Network looked available but the server could not be reached.
            is IOException -> TranslationError.ServiceUnavailable
            is SerializationException, is IllegalArgumentException -> TranslationError.BadResponse
            else -> TranslationError.Unknown()
        }

        private fun mapHttp(e: HttpException): TranslationError {
            val response = e.response()
            val code = try {
                response?.errorBody()?.string()?.let {
                    TranslationApi.json.decodeFromString(ErrorEnvelopeDto.serializer(), it).error.code
                }
            } catch (_: Exception) {
                null
            }
            return when (code) {
                "UNSUPPORTED_LANGUAGE", "UNSUPPORTED_LANGUAGE_PAIR", "AUTO_DETECTION_UNAVAILABLE" ->
                    TranslationError.UnsupportedPair(code)
                "TEXT_TOO_LONG", "PAYLOAD_TOO_LARGE" -> TranslationError.TooLong(MAX_TEXT_CHARS)
                "RATE_LIMITED" -> TranslationError.RateLimited(response?.headers()?.get("Retry-After")?.toIntOrNull())
                "PROVIDER_TIMEOUT" -> TranslationError.Timeout
                "PROVIDER_NOT_CONFIGURED" -> TranslationError.NotConfigured
                "TRANSLATION_REJECTED" -> TranslationError.Rejected
                "PROVIDER_BAD_RESPONSE" -> TranslationError.BadResponse
                "PROVIDER_UNAVAILABLE" -> TranslationError.ServiceUnavailable
                "UNAUTHENTICATED", "INVALID_REFRESH_TOKEN", "REFRESH_TOKEN_REUSED" -> TranslationError.Unauthenticated
                "QUOTA_EXCEEDED" -> TranslationError.QuotaExceeded
                "FEATURE_REQUIRES_PLUS" -> TranslationError.FeatureRequiresPlus
                else -> when (e.code()) {
                    401 -> TranslationError.Unauthenticated
                    402 -> TranslationError.QuotaExceeded
                    403 -> TranslationError.FeatureRequiresPlus
                    429 -> TranslationError.RateLimited(response?.headers()?.get("Retry-After")?.toIntOrNull())
                    504, 408 -> TranslationError.Timeout
                    in 500..599 -> TranslationError.ServiceUnavailable
                    else -> TranslationError.Unknown(code)
                }
            }
        }
    }
}
