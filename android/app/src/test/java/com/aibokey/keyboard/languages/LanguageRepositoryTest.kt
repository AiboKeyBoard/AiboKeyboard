package com.aibokey.keyboard.languages

import com.aibokey.keyboard.translation.TranslationApi
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LanguageRepositoryTest {

    private class MemoryCache(var value: String? = null) : LanguageCacheStore {
        override suspend fun readLanguageCache() = value
        override suspend fun writeLanguageCache(json: String?) { value = json }
    }

    private lateinit var server: MockWebServer
    private lateinit var cache: MemoryCache
    private lateinit var repo: LanguageRepository

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        cache = MemoryCache()
        repo = LanguageRepository(TranslationApi.create(server.url("/").toString()), cache)
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun `starts with the bundled list`() {
        val catalog = repo.catalog.value
        assertFalse(catalog.fromServer)
        assertEquals(Languages.bundled, catalog.languages)
    }

    @Test
    fun `refresh replaces the list with server capabilities and caches it`() = runTest {
        server.enqueue(MockResponse().setBody(SERVER_BODY))

        assertTrue(repo.refresh())

        val catalog = repo.catalog.value
        assertTrue(catalog.fromServer)
        assertFalse(catalog.autoDetection)
        assertEquals(listOf("en", "si"), catalog.languages.map { it.code })
        assertEquals(Quality.LIMITED, repo.find("si")!!.quality)
        assertNull("languages without translation support are hidden", repo.find("xx"))
        assertNotNull(cache.value)
    }

    @Test
    fun `failed refresh keeps the current list`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))
        assertFalse(repo.refresh())
        assertEquals(Languages.bundled, repo.catalog.value.languages)
        assertNull(cache.value)
    }

    @Test
    fun `empty server list is ignored`() = runTest {
        server.enqueue(MockResponse().setBody("""{"languages":[],"auto_detection":true,"provider":"x"}"""))
        assertFalse(repo.refresh())
        assertEquals(Languages.bundled, repo.catalog.value.languages)
    }

    @Test
    fun `cached list loads offline and corrupt cache is ignored`() = runTest {
        cache.value = SERVER_BODY
        repo.loadCached()
        assertEquals(listOf("en", "si"), repo.catalog.value.languages.map { it.code })

        val fresh = LanguageRepository(TranslationApi.create(server.url("/").toString()), MemoryCache("{broken"))
        fresh.loadCached()
        assertEquals(Languages.bundled, fresh.catalog.value.languages)
    }

    @Test
    fun `clear cache restores bundled list`() = runTest {
        server.enqueue(MockResponse().setBody(SERVER_BODY))
        repo.refresh()
        repo.clearCache()
        assertNull(cache.value)
        assertFalse(repo.catalog.value.fromServer)
    }

    private companion object {
        const val SERVER_BODY = """{"languages":[""" +
            """{"code":"en","name":"English","native_name":"English","translation":true,"detection":true,"quality":"good"},""" +
            """{"code":"si","name":"Sinhala","native_name":"සිංහල","translation":true,"detection":true,"quality":"limited"},""" +
            """{"code":"xx","name":"Detect only","translation":false,"detection":true}""" +
            """],"auto_detection":false,"provider":"deepseek"}"""
    }
}
