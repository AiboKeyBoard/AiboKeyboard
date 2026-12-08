package com.aibokey.keyboard.translation

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class TranslationErrorMappingTest {

    @Test
    fun `maps auth and quota error codes`() {
        assertEquals(TranslationError.Unauthenticated, map("UNAUTHENTICATED", 401))
        assertEquals(TranslationError.QuotaExceeded, map("QUOTA_EXCEEDED", 402))
        assertEquals(TranslationError.FeatureRequiresPlus, map("FEATURE_REQUIRES_PLUS", 403))
        assertTrue(map("QUOTA_EXCEEDED", 402) is TranslationError.QuotaExceeded)
    }

    private fun map(code: String, http: Int): TranslationError {
        val body = """{"error":{"code":"$code","message":"x","request_id":"1"}}"""
            .toResponseBody("application/json".toMediaType())
        val exception = HttpException(Response.error<Unit>(http, body))
        return DefaultTranslationRepository.mapException(exception)
    }
}
