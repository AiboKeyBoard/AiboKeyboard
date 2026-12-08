package com.aibokey.keyboard.translation

import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

interface TranslationApi {
    @POST("api/v1/translations")
    suspend fun translate(@Body body: TranslationRequestDto): TranslationResponseDto

    @GET("api/v1/languages")
    suspend fun languages(): LanguagesResponseDto

    @POST("api/v1/languages/detect")
    suspend fun detect(@Body body: DetectionRequestDto): DetectionResponseDto

    @POST("api/v1/screen-translations")
    suspend fun translateScreen(@Body body: ScreenTranslationRequestDto): ScreenTranslationResponseDto

    @GET("health/live")
    suspend fun health(): HealthDto

    @POST("api/v1/auth/nonce")
    suspend fun authNonce(): GoogleNonceDto

    @POST("api/v1/auth/google")
    suspend fun authGoogle(@Body body: GoogleAuthRequestDto): AuthTokensDto

    @POST("api/v1/auth/refresh")
    suspend fun authRefresh(@Body body: RefreshRequestDto): AuthTokensDto

    @POST("api/v1/auth/logout")
    suspend fun authLogout(@Body body: RefreshRequestDto): Unit

    @GET("api/v1/me")
    suspend fun me(): MeResponseDto

    @DELETE("api/v1/me")
    suspend fun deleteMe(): Unit

    @POST("api/v1/billing/google/verify")
    suspend fun verifyPurchase(@Body body: VerifyPurchaseRequestDto): MeResponseDto

    companion object {
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

        /**
         * No logging interceptor on purpose: request bodies are private user messages.
         * JWT access tokens are attached to authenticated routes; refresh uses a separate client path.
         */
        fun defaultHttpClient(
            accessToken: () -> String? = { null },
            authenticator: Authenticator = Authenticator.NONE,
        ): OkHttpClient = OkHttpClient.Builder()
            .addInterceptor(BearerTokenInterceptor(accessToken))
            .authenticator(authenticator)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        fun create(baseUrl: String, client: OkHttpClient = defaultHttpClient()): TranslationApi =
            Retrofit.Builder()
                .baseUrl(if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/")
                .client(client)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(TranslationApi::class.java)

        fun create(
            baseUrl: String,
            accessToken: () -> String?,
            authenticator: Authenticator = Authenticator.NONE,
        ): TranslationApi = create(baseUrl, defaultHttpClient(accessToken, authenticator))
    }
}

class BearerTokenInterceptor(private val accessToken: () -> String?) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val token = accessToken()?.takeIf { it.isNotBlank() }
        if (token == null || request.header("Authorization") != null) {
            return chain.proceed(request)
        }
        return chain.proceed(
            request.newBuilder().header("Authorization", "Bearer $token").build(),
        )
    }
}

/** Shared helper for attaching a refreshed access token after Authenticator recovers a 401. */
fun Request.withBearer(token: String): Request =
    newBuilder().header("Authorization", "Bearer $token").build()
