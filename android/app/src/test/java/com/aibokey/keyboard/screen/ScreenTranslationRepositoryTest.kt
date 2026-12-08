package com.aibokey.keyboard.screen

import com.aibokey.keyboard.translation.NetworkCheck
import com.aibokey.keyboard.translation.TranslationApi
import com.aibokey.keyboard.translation.TranslationError
import com.aibokey.keyboard.translation.TranslationMode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class ScreenTranslationRepositoryTest {

    private lateinit var server: MockWebServer
    private var network = NetworkCheck.OK
    private lateinit var repository: ScreenTranslationRepository

    private fun segment(id: String, text: String) = OcrSegment(id, text, OcrBlock(text, 0, 0, 10, 10), truncated = false)

    private val segments = listOf(segment("s0", "Bonjour"), segment("s1", "12 Mars"), segment("s2", "Merci"))

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = OkHttpClient.Builder()
            .readTimeout(1, TimeUnit.SECONDS)
            .callTimeout(2, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
        repository = ScreenTranslationRepository(TranslationApi.create(server.url("/").toString(), client)) { network }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun json(body: String, status: Int = 200) =
        MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(body)

    private suspend fun translate() = repository.translate(segments, "auto", "en", TranslationMode.NATURAL)

    @Test
    fun `mixed segment statuses map in request order and send only text and ids`() = runTest {
        server.enqueue(
            json(
                """{"segments":[
                  {"id":"s2","status":"error","error_code":"TRANSLATION_REJECTED"},
                  {"id":"s0","status":"ok","translated_text":"Hello","uncertain":true},
                  {"id":"s1","status":"skipped"}
                ],"provider":"deepseek","request_id":"r1"}""",
            ),
        )

        val translation = (translate() as ScreenTranslationResult.Success).translation

        assertFalse(translation.isMock)
        assertEquals(listOf("s0", "s1", "s2"), translation.items.map { it.id })
        val (ok, skipped, failed) = translation.items
        assertEquals("Hello", ok.translated)
        assertTrue(ok.uncertain)
        assertFalse(ok.failed)
        assertNull(skipped.translated)
        assertNull(skipped.errorCode)
        assertFalse(skipped.failed)
        assertEquals("TRANSLATION_REJECTED", failed.errorCode)
        assertTrue(failed.failed)

        val recorded = server.takeRequest()
        assertEquals("/api/v1/screen-translations", recorded.path)
        val sent = Json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        assertEquals(setOf("segments", "source_language", "target_language", "mode"), sent.keys)
        assertEquals("auto", sent["source_language"]!!.jsonPrimitive.content)
        assertEquals("natural", sent["mode"]!!.jsonPrimitive.content)
        val first = sent["segments"]!!.jsonArray.first().jsonObject
        assertEquals(setOf("id", "text"), first.keys)
        assertEquals("Bonjour", first["text"]!!.jsonPrimitive.content)
    }

    @Test
    fun `segments missing from the response are reported, not hidden`() = runTest {
        server.enqueue(json("""{"segments":[{"id":"s0","status":"ok","translated_text":"Hello"}],"provider":"mock"}"""))

        val translation = (translate() as ScreenTranslationResult.Success).translation

        assertTrue(translation.isMock)
        assertEquals(listOf(null, "MISSING", "MISSING"), translation.items.map { it.errorCode })
        assertTrue(translation.items.drop(1).all { it.failed })
    }

    @Test
    fun `error without a code is still a failure`() = runTest {
        server.enqueue(json("""{"segments":[{"id":"s0","status":"error"}],"provider":"deepseek"}"""))
        val item = (translate() as ScreenTranslationResult.Success).translation.items.first()
        assertEquals("UNKNOWN", item.errorCode)
    }

    @Test
    fun `whole-request errors map to typed errors`() = runTest {
        server.enqueue(json("""{"error":{"code":"PROVIDER_UNAVAILABLE","message":"m","request_id":"r"}}""", 503))
        assertEquals(ScreenTranslationResult.Failure(TranslationError.ServiceUnavailable), translate())
        server.enqueue(json("""{"error":{"code":"RATE_LIMITED","message":"m","request_id":"r"}}""", 429).setHeader("Retry-After", "4"))
        assertEquals(ScreenTranslationResult.Failure(TranslationError.RateLimited(4)), translate())
        server.enqueue(json("{broken"))
        assertEquals(ScreenTranslationResult.Failure(TranslationError.BadResponse), translate())
    }

    @Test
    fun `empty input and no network never reach the server`() = runTest {
        assertEquals(
            ScreenTranslationResult.Failure(TranslationError.Empty),
            repository.translate(emptyList(), "auto", "en", TranslationMode.NATURAL),
        )
        network = NetworkCheck.OFFLINE
        assertEquals(ScreenTranslationResult.Failure(TranslationError.Offline), translate())
        network = NetworkCheck.METERED_BLOCKED
        assertEquals(ScreenTranslationResult.Failure(TranslationError.MeteredBlocked), translate())
        assertEquals(0, server.requestCount)
    }
}
