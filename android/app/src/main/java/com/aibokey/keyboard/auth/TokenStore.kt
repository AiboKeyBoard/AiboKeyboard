package com.aibokey.keyboard.auth

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.aibokey.keyboard.settings.SecretCipher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AuthTokens(val accessToken: String, val refreshToken: String)

class TokenStore(
    private val dataStore: DataStore<Preferences>,
    private val secrets: SecretCipher,
) {
    private object Keys {
        val access = stringPreferencesKey("access_token_encrypted")
        val refresh = stringPreferencesKey("refresh_token_encrypted")
    }

    private val mutex = Mutex()
    private val _tokens = MutableStateFlow<AuthTokens?>(null)
    val tokens: StateFlow<AuthTokens?> = _tokens

    @Volatile
    var cachedAccessToken: String? = null
        private set

    suspend fun hydrate() = mutex.withLock {
        val prefs = dataStore.data.first()
        val access = prefs[Keys.access]?.let(secrets::decrypt)
        val refresh = prefs[Keys.refresh]?.let(secrets::decrypt)
        if (!access.isNullOrBlank() && !refresh.isNullOrBlank()) {
            val pair = AuthTokens(access, refresh)
            _tokens.value = pair
            cachedAccessToken = access
        } else {
            _tokens.value = null
            cachedAccessToken = null
        }
    }

    suspend fun save(tokens: AuthTokens) = mutex.withLock {
        val accessEnc = secrets.encrypt(tokens.accessToken)
        val refreshEnc = secrets.encrypt(tokens.refreshToken)
        dataStore.edit {
            it[Keys.access] = accessEnc
            it[Keys.refresh] = refreshEnc
        }
        _tokens.value = tokens
        cachedAccessToken = tokens.accessToken
    }

    suspend fun clear() = mutex.withLock {
        dataStore.edit {
            it.remove(Keys.access)
            it.remove(Keys.refresh)
        }
        _tokens.value = null
        cachedAccessToken = null
    }

    suspend fun current(): AuthTokens? = mutex.withLock { _tokens.value }
}
