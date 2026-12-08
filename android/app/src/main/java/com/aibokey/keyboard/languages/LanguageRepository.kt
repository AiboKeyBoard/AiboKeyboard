package com.aibokey.keyboard.languages

import com.aibokey.keyboard.translation.LanguagesResponseDto
import com.aibokey.keyboard.translation.TranslationApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface LanguageCacheStore {
    suspend fun readLanguageCache(): String?
    suspend fun writeLanguageCache(json: String?)
}

data class LanguageCatalog(
    val languages: List<Language>,
    val autoDetection: Boolean,
    val fromServer: Boolean,
)

class LanguageRepository(
    private val api: TranslationApi,
    private val cache: LanguageCacheStore,
) {
    private val _catalog = MutableStateFlow(LanguageCatalog(Languages.bundled, autoDetection = true, fromServer = false))
    val catalog: StateFlow<LanguageCatalog> = _catalog.asStateFlow()

    fun find(code: String): Language? = _catalog.value.languages.firstOrNull { it.code == code }

    /** Loads the cached server list, if any. Cheap; call at startup. */
    suspend fun loadCached() {
        val cached = cache.readLanguageCache() ?: return
        parse(cached)?.let { _catalog.value = it }
    }

    /** Fetches the server's capability list. Returns false (keeping the current list) on any failure. */
    suspend fun refresh(): Boolean = try {
        val dto = api.languages()
        val catalog = dto.toCatalog()
        if (catalog.languages.isNotEmpty()) {
            _catalog.value = catalog
            cache.writeLanguageCache(TranslationApi.json.encodeToString(LanguagesResponseDto.serializer(), dto))
            true
        } else {
            false
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    suspend fun clearCache() {
        cache.writeLanguageCache(null)
        _catalog.value = LanguageCatalog(Languages.bundled, autoDetection = true, fromServer = false)
    }

    private fun parse(json: String): LanguageCatalog? = try {
        TranslationApi.json.decodeFromString(LanguagesResponseDto.serializer(), json).toCatalog()
    } catch (_: Exception) {
        null
    }

    private fun LanguagesResponseDto.toCatalog() = LanguageCatalog(
        languages = languages.filter { it.translation }.map {
            Language(
                code = it.code,
                name = it.name,
                nativeName = it.nativeName,
                quality = if (it.quality == "limited") Quality.LIMITED else Quality.GOOD,
                detection = it.detection,
            )
        },
        autoDetection = autoDetection,
        fromServer = true,
    )
}
