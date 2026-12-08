package com.aibokey.keyboard.translation

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class TranslationRepositoryTest {

    private lateinit var server: MockWebServer
    private var network = NetworkCheck.OK
    private lateinit var repository: DefaultTranslationRepository

    private val request = TranslationRequest(
        text = "oyata kohomada?",
        sourceLanguage = "si",
        targetLanguage = "en",
        mode = TranslationMode.NATURAL,
    )

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = OkHttpClient.Builder()
            .readTimeout(1, TimeUnit.SECONDS)
            .callTimeout(2, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
        val api = TranslationApi.create(server.url("/").toString(), client)
        repository = DefaultTranslationRepository(api, { network })
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun success(body: String = SUCCESS_BODY) =
        MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(body)

    private fun error(status: Int, code: String) = MockResponse()
        .setResponseCode(status)
        .setHeader("Content-Type", "application/json")
        .setBody("""{"error":{"code":"$code","message":"m","request_id":"r1"}}""")

    @Test
    fun `successful translation maps all fields and sends the wire format`() = runTest {
        server.enqueue(success())

        val result = repository.translate(request.copy(politeness = Politeness.POLITE))

        val translation = (result as TranslationResult.Success).translation
        assertEquals("How are you?", translation.text)
        assertEquals("si", translation.detectedSourceLanguage)
        assertEquals(TranslationMode.NATURAL, translation.mode)
        assertEquals("deepseek", translation.provider)
        assertFalse(translation.isMock)
        assertFalse(translation.uncertain)

        val recorded = server.takeRequest()
        assertEquals("/api/v1/translations", recorded.path)
        val sent = Json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        assertEquals("oyata kohomada?", sent["text"]!!.jsonPrimitive.content)
        assertEquals("si", sent["source_language"]!!.jsonPrimitive.content)
        assertEquals("en", sent["target_language"]!!.jsonPrimitive.content)
        assertEquals("natural", sent["mode"]!!.jsonPrimitive.content)
        assertEquals("polite", sent["politeness"]!!.jsonPrimitive.content)
    }

    @Test
    fun `default politeness is omitted from the request`() = runTest {
        server.enqueue(success())
        repository.translate(request)
        val sent = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertFalse(sent.containsKey("politeness"))
    }

    @Test
    fun `mock provider responses are flagged`() = runTest {
        server.enqueue(success(SUCCESS_BODY.replace("\"deepseek\"", "\"mock\"")))
        val translation = (repository.translate(request) as TranslationResult.Success).translation
        assertTrue(translation.isMock)
    }

    @Test
    fun `unknown response fields are ignored`() = runTest {
        server.enqueue(success(SUCCESS_BODY.replace("{", "{\"future_field\":1,")))
        assertTrue(repository.translate(request) is TranslationResult.Success)
    }

    @Test
    fun `blank translated text is a bad response`() = runTest {
        server.enqueue(success(SUCCESS_BODY.replace("How are you?", "  ")))
        assertEquals(TranslationResult.Failure(TranslationError.BadResponse), repository.translate(request))
    }

    @Test
    fun `malformed json is a bad response`() = runTest {
        server.enqueue(success("{not json"))
        assertEquals(TranslationResult.Failure(TranslationError.BadResponse), repository.translate(request))
    }

    @Test
    fun `local validation never reaches the network`() = runTest {
        assertEquals(TranslationResult.Failure(TranslationError.Empty), repository.translate(request.copy(text = "   ")))
        assertEquals(
            TranslationResult.Failure(TranslationError.TooLong(DefaultTranslationRepository.MAX_TEXT_CHARS)),
            repository.translate(request.copy(text = "a".repeat(DefaultTranslationRepository.MAX_TEXT_CHARS + 1))),
        )
        assertEquals(
            TranslationResult.Failure(TranslationError.SameLanguage),
            repository.translate(request.copy(sourceLanguage = "en")),
        )
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `auto source with any target is allowed`() = runTest {
        server.enqueue(success())
        assertTrue(repository.translate(request.copy(sourceLanguage = "auto")) is TranslationResult.Success)
    }

    @Test
    fun `offline and metered-blocked short circuit`() = runTest {
        network = NetworkCheck.OFFLINE
        assertEquals(TranslationResult.Failure(TranslationError.Offline), repository.translate(request))
        network = NetworkCheck.METERED_BLOCKED
        assertEquals(TranslationResult.Failure(TranslationError.MeteredBlocked), repository.translate(request))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `backend error codes map to typed errors`() = runTest {
        val cases = listOf(
            error(422, "UNSUPPORTED_LANGUAGE") to TranslationError.UnsupportedPair("UNSUPPORTED_LANGUAGE"),
            error(422, "UNSUPPORTED_LANGUAGE_PAIR") to TranslationError.UnsupportedPair("UNSUPPORTED_LANGUAGE_PAIR"),
            error(422, "AUTO_DETECTION_UNAVAILABLE") to TranslationError.UnsupportedPair("AUTO_DETECTION_UNAVAILABLE"),
            error(413, "TEXT_TOO_LONG") to TranslationError.TooLong(DefaultTranslationRepository.MAX_TEXT_CHARS),
            error(504, "PROVIDER_TIMEOUT") to TranslationError.Timeout,
            error(503, "PROVIDER_NOT_CONFIGURED") to TranslationError.NotConfigured,
            error(503, "PROVIDER_UNAVAILABLE") to TranslationError.ServiceUnavailable,
            error(422, "TRANSLATION_REJECTED") to TranslationError.Rejected,
            error(502, "PROVIDER_BAD_RESPONSE") to TranslationError.BadResponse,
            error(400, "SOMETHING_NEW") to TranslationError.Unknown("SOMETHING_NEW"),
        )
        for ((response, expected) in cases) {
            server.enqueue(response)
            assertEquals(expected.toString(), TranslationResult.Failure(expected), repository.translate(request))
        }
    }

    @Test
    fun `rate limit carries retry-after`() = runTest {
        server.enqueue(error(429, "RATE_LIMITED").setHeader("Retry-After", "7"))
        assertEquals(TranslationResult.Failure(TranslationError.RateLimited(7)), repository.translate(request))
    }

    @Test
    fun `non-envelope http errors fall back to status codes`() = runTest {
        server.enqueue(MockResponse().setResponseCode(502).setBody("<html>bad gateway</html>"))
        assertEquals(TranslationResult.Failure(TranslationError.ServiceUnavailable), repository.translate(request))
        server.enqueue(MockResponse().setResponseCode(429))
        assertEquals(TranslationResult.Failure(TranslationError.RateLimited(null)), repository.translate(request))
    }

    @Test
    fun `read timeout maps to timeout`() = runTest {
        server.enqueue(success().setBodyDelay(3, TimeUnit.SECONDS))
        assertEquals(TranslationResult.Failure(TranslationError.Timeout), repository.translate(request))
    }

    @Test
    fun `dropped connection maps to service unavailable`() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertEquals(TranslationResult.Failure(TranslationError.ServiceUnavailable), repository.translate(request))
    }

    @Test
    fun `retryable classification`() {
        assertTrue(TranslationError.Timeout.retryable)
        assertTrue(TranslationError.Offline.retryable)
        assertTrue(TranslationError.RateLimited(3).retryable)
        assertFalse(TranslationError.SameLanguage.retryable)
        assertFalse(TranslationError.Rejected.retryable)
        assertFalse(TranslationError.NotConfigured.retryable)
        assertFalse(TranslationError.TooLong(10).retryable)
    }

    private companion object {
        const val SUCCESS_BODY = """{"translated_text":"How are you?","source_language":"si","target_language":"en",""" +
            """"mode":"natural","detected_source_language":"si","uncertain":false,"provider":"deepseek","request_id":"abc"}"""
    }
}
