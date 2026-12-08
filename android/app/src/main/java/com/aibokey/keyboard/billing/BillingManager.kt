package com.aibokey.keyboard.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.aibokey.keyboard.auth.AuthRepository
import com.aibokey.keyboard.translation.MeResponseDto
import com.aibokey.keyboard.translation.TranslationApi
import com.aibokey.keyboard.translation.VerifyPurchaseRequestDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class BillingManager(
    context: Context,
    private val api: TranslationApi,
    private val authRepository: AuthRepository,
) : PurchasesUpdatedListener {

    companion object {
        const val PRODUCT_ID = "aibokey_plus"
        const val BASE_PLAN_MONTHLY = "monthly"
        const val BASE_PLAN_YEARLY = "yearly"
    }

    private val _productDetails = MutableStateFlow<ProductDetails?>(null)
    val productDetails: StateFlow<ProductDetails?> = _productDetails.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var pendingVerify: ((Result<MeResponseDto>) -> Unit)? = null

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().build(),
        )
        .build()

    fun startConnection(onReady: (Boolean) -> Unit = {}) {
        if (client.isReady) {
            onReady(true)
            return
        }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                onReady(result.responseCode == BillingClient.BillingResponseCode.OK)
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    suspend fun queryProductDetails(): ProductDetails? {
        ensureConnected()
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PRODUCT_ID)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val params = QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()
        val result = suspendCancellableCoroutine { cont ->
            client.queryProductDetailsAsync(params) { billingResult, detailsList ->
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    cont.resume(detailsList.firstOrNull())
                } else {
                    _lastError.value = billingResult.debugMessage
                    cont.resume(null)
                }
            }
        }
        _productDetails.value = result
        return result
    }

    suspend fun launchSubscription(activity: Activity, basePlanId: String): Result<MeResponseDto> {
        val details = _productDetails.value ?: queryProductDetails()
            ?: return Result.failure(IllegalStateException("Subscription product unavailable"))
        val offer = details.subscriptionOfferDetails
            ?.firstOrNull { it.basePlanId == basePlanId }
            ?: return Result.failure(IllegalStateException("Offer $basePlanId unavailable"))
        val me = authRepository.refreshMe()
            ?: return Result.failure(IllegalStateException("Sign in required"))
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offer.offerToken)
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .setObfuscatedAccountId(me.obfuscatedAccountId.take(64))
            .build()
        return suspendCancellableCoroutine { cont ->
            pendingVerify = { cont.resume(it) }
            val launch = client.launchBillingFlow(activity, flowParams)
            if (launch.responseCode != BillingClient.BillingResponseCode.OK) {
                pendingVerify = null
                cont.resume(Result.failure(IllegalStateException(launch.debugMessage)))
            }
        }
    }

    suspend fun restorePurchases(): Result<MeResponseDto?> {
        ensureConnected()
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val purchases = suspendCancellableCoroutine<List<Purchase>> { cont ->
            client.queryPurchasesAsync(params) { result, list ->
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    cont.resume(list)
                } else {
                    cont.resume(emptyList())
                }
            }
        }
        var last: MeResponseDto? = null
        for (purchase in purchases) {
            if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                last = verifyPurchase(purchase).getOrThrow()
            }
        }
        return Result.success(last)
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        val callback = pendingVerify
        pendingVerify = null
        if (callback == null) return
        if (result.responseCode != BillingClient.BillingResponseCode.OK || purchases.isNullOrEmpty()) {
            callback(Result.failure(IllegalStateException(result.debugMessage.ifBlank { "Purchase cancelled" })))
            return
        }
        val purchase = purchases.first()
        // Verification runs on a background coroutine from the UI layer via restore/launch callers;
        // here we block briefly through runBlocking-free path by posting to callback after sync verify attempt.
        try {
            val me = kotlinx.coroutines.runBlocking { verifyPurchase(purchase).getOrThrow() }
            callback(Result.success(me))
        } catch (e: Exception) {
            callback(Result.failure(e))
        }
    }

    private suspend fun verifyPurchase(purchase: Purchase): Result<MeResponseDto> {
        val me = api.verifyPurchase(
            VerifyPurchaseRequestDto(
                purchaseToken = purchase.purchaseToken,
                productId = purchase.products.firstOrNull() ?: PRODUCT_ID,
            ),
        )
        if (!purchase.isAcknowledged) {
            val params = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            client.acknowledgePurchase(params) { /* server also acknowledges */ }
        }
        authRepository.refreshMe()
        return Result.success(me)
    }

    private suspend fun ensureConnected() {
        if (client.isReady) return
        suspendCancellableCoroutine { cont ->
            startConnection { ok -> cont.resume(ok) }
        }
    }
}
