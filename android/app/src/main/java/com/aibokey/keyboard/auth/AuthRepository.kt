package com.aibokey.keyboard.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.aibokey.keyboard.translation.GoogleAuthRequestDto
import com.aibokey.keyboard.translation.MeResponseDto
import com.aibokey.keyboard.translation.RefreshRequestDto
import com.aibokey.keyboard.translation.TranslationApi
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface AuthState {
    data object SignedOut : AuthState
    data object Loading : AuthState
    data class SignedIn(val me: MeResponseDto) : AuthState
    data class Error(val message: String) : AuthState
}

class AuthRepository(
    private val context: Context,
    private val api: TranslationApi,
    private val tokenStore: TokenStore,
    private val googleWebClientId: String,
    private val credentialManager: CredentialManager = CredentialManager.create(context),
) {
    private val _state = MutableStateFlow<AuthState>(
        if (tokenStore.cachedAccessToken != null) AuthState.Loading else AuthState.SignedOut,
    )
    val state: StateFlow<AuthState> = _state.asStateFlow()

    val isSignedIn: Boolean get() = tokenStore.cachedAccessToken != null

    suspend fun restoreSession() {
        tokenStore.hydrate()
        if (tokenStore.cachedAccessToken == null) {
            _state.value = AuthState.SignedOut
            return
        }
        _state.value = AuthState.Loading
        runCatching { api.me() }
            .onSuccess { _state.value = AuthState.SignedIn(it) }
            .onFailure {
                tokenStore.clear()
                _state.value = AuthState.SignedOut
            }
    }

    suspend fun signInWithGoogle(): Result<MeResponseDto> {
        if (googleWebClientId.isBlank()) {
            val err = AuthState.Error("Google Sign-In is not configured for this build.")
            _state.value = err
            return Result.failure(IllegalStateException(err.message))
        }
        _state.value = AuthState.Loading
        return try {
            // The backend only accepts an ID token that echoes this short-lived nonce, so a captured
            // token cannot be replayed later.
            val nonce = api.authNonce().nonce
            val option = GetGoogleIdOption.Builder()
                .setServerClientId(googleWebClientId)
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(true)
                .setNonce(nonce)
                .build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val result = credentialManager.getCredential(context, request)
            val credential = result.credential
            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                throw IllegalStateException("Unexpected credential type")
            }
            val googleId = GoogleIdTokenCredential.createFrom(credential.data)
            val tokens = api.authGoogle(GoogleAuthRequestDto(googleId.idToken, nonce))
            tokenStore.save(AuthTokens(tokens.accessToken, tokens.refreshToken))
            val me = api.me()
            _state.value = AuthState.SignedIn(me)
            Result.success(me)
        } catch (e: GetCredentialException) {
            _state.value = AuthState.Error(e.message ?: "Google sign-in was cancelled.")
            Result.failure(e)
        } catch (e: Exception) {
            _state.value = AuthState.Error(e.message ?: "Sign-in failed.")
            Result.failure(e)
        }
    }

    suspend fun refreshMe(): MeResponseDto? {
        if (tokenStore.cachedAccessToken == null) {
            _state.value = AuthState.SignedOut
            return null
        }
        return runCatching { api.me() }
            .onSuccess { _state.value = AuthState.SignedIn(it) }
            .onFailure {
                tokenStore.clear()
                _state.value = AuthState.SignedOut
            }
            .getOrNull()
    }

    suspend fun signOut() {
        val refresh = tokenStore.current()?.refreshToken
        if (!refresh.isNullOrBlank()) {
            runCatching { api.authLogout(RefreshRequestDto(refresh)) }
        }
        tokenStore.clear()
        runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
        _state.value = AuthState.SignedOut
    }

    suspend fun deleteAccount(): Result<Unit> {
        return runCatching {
            api.deleteMe()
            tokenStore.clear()
            runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
            _state.value = AuthState.SignedOut
        }
    }
}
