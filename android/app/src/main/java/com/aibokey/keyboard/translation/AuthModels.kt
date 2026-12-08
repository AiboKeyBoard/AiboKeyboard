package com.aibokey.keyboard.translation

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GoogleAuthRequestDto(
    @SerialName("id_token") val idToken: String,
    /** Server-issued nonce that was passed to Google Sign-In; the backend checks it against the ID token. */
    val nonce: String? = null,
)

@Serializable
data class GoogleNonceDto(
    val nonce: String,
    @SerialName("expires_in") val expiresIn: Int = 300,
)

@Serializable
data class RefreshRequestDto(@SerialName("refresh_token") val refreshToken: String)

@Serializable
data class AuthTokensDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("token_type") val tokenType: String = "Bearer",
    @SerialName("expires_in") val expiresIn: Int = 900,
)

@Serializable
data class QuotaBucketDto(
    val limit: Int,
    val used: Int,
    val remaining: Int,
    @SerialName("period_key") val periodKey: String = "",
    @SerialName("resets_at") val resetsAt: String = "",
)

@Serializable
data class SubscriptionInfoDto(
    val status: String? = null,
    @SerialName("product_id") val productId: String? = null,
    @SerialName("base_plan_id") val basePlanId: String? = null,
    @SerialName("current_period_end") val currentPeriodEnd: String? = null,
    @SerialName("auto_renewing") val autoRenewing: Boolean? = null,
)

@Serializable
data class MeResponseDto(
    @SerialName("user_id") val userId: String,
    val email: String = "",
    @SerialName("obfuscated_account_id") val obfuscatedAccountId: String = "",
    val plan: String = "free",
    val subscription: SubscriptionInfoDto? = null,
    val quota: Map<String, QuotaBucketDto> = emptyMap(),
)

@Serializable
data class VerifyPurchaseRequestDto(
    @SerialName("purchase_token") val purchaseToken: String,
    @SerialName("product_id") val productId: String,
)
