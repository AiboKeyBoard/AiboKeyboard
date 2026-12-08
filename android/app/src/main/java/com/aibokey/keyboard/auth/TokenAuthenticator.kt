package com.aibokey.keyboard.auth

import com.aibokey.keyboard.translation.RefreshRequestDto
import com.aibokey.keyboard.translation.TranslationApi
import com.aibokey.keyboard.translation.withBearer
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/**
 * Single-flight refresh: parallel keyboard/API 401s share one refresh call.
 */
class TokenAuthenticator(
    private val tokenStore: TokenStore,
    private val refreshApi: TranslationApi,
) : Authenticator {
    private val mutex = Mutex()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (responseCount(response) >= 2) return null
        return runBlocking {
            mutex.withLock {
                val current = tokenStore.current() ?: return@withLock null
                val failedToken = response.request.header("Authorization")?.removePrefix("Bearer ")?.trim()
                // Another caller may already have refreshed.
                if (failedToken != null && failedToken != current.accessToken) {
                    return@withLock response.request.withBearer(current.accessToken)
                }
                val refreshed = runCatching {
                    refreshApi.authRefresh(RefreshRequestDto(current.refreshToken))
                }.getOrNull() ?: run {
                    tokenStore.clear()
                    return@withLock null
                }
                val tokens = AuthTokens(refreshed.accessToken, refreshed.refreshToken)
                tokenStore.save(tokens)
                response.request.withBearer(tokens.accessToken)
            }
        }
    }

    private fun responseCount(response: Response): Int {
        var result = 1
        var prior = response.priorResponse
        while (prior != null) {
            result++
            prior = prior.priorResponse
        }
        return result
    }
}
