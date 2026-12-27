package com.example.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.example.data.VyroConstants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VyroBillingUiState(
    val isConnected: Boolean = false,
    val livePriceLabel: String? = null,
    val isSubscribed: Boolean = false,
    val isLoading: Boolean = false,
    val statusMessage: String = "Connecting to Google Play Billing (Live Mode)...",
)

/**
 * Google Play Billing v7 wrapper for VYRO Premium (com.vyro.video).
 * Strictly enforces live Play Store subscriptions — zero fake/mock unlocks.
 */
class VyroBillingManager(
    context: Context,
    private val onVerifiedSubscriptionToken: (purchaseToken: String, productId: String) -> Unit = { _, _ -> },
) : PurchasesUpdatedListener {

    private val _state = MutableStateFlow(VyroBillingUiState())
    val state: StateFlow<VyroBillingUiState> = _state.asStateFlow()

    private var cachedProductDetails: ProductDetails? = null

    private val billingClient: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            com.android.billingclient.api.PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    fun startConnection() {
        if (billingClient.isReady) {
            querySubscriptionProduct()
            queryActivePurchases()
            return
        }
        _state.value = _state.value.copy(isLoading = true, statusMessage = "Connecting to Google Play...")
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    _state.value = _state.value.copy(
                        isConnected = true,
                        isLoading = false,
                        statusMessage = "Connected to Google Play Billing (Live Mode)."
                    )
                    querySubscriptionProduct()
                    queryActivePurchases()
                } else {
                    _state.value = _state.value.copy(
                        isConnected = false,
                        isLoading = false,
                        statusMessage = "Google Play Billing unavailable: ${result.debugMessage.ifBlank { "Open from Play Store build" }}"
                    )
                }
            }

            override fun onBillingServiceDisconnected() {
                _state.value = _state.value.copy(isConnected = false, statusMessage = "Play Billing disconnected. Tap retry.")
            }
        })
    }

    private fun querySubscriptionProduct() {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(VyroConstants.PREMIUM_PRODUCT_ID)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(product))
            .build()
        billingClient.queryProductDetailsAsync(params) { result, detailsList ->
            val details = detailsList.firstOrNull()
            if (result.responseCode == BillingClient.BillingResponseCode.OK && details != null) {
                cachedProductDetails = details
                val price = details.subscriptionOfferDetails
                    ?.firstOrNull()
                    ?.pricingPhases
                    ?.pricingPhaseList
                    ?.lastOrNull()
                    ?.formattedPrice
                _state.value = _state.value.copy(
                    livePriceLabel = price,
                    statusMessage = "Live subscription ready via Google Play."
                )
            } else {
                _state.value = _state.value.copy(
                    livePriceLabel = null,
                    statusMessage = "Product '${VyroConstants.PREMIUM_PRODUCT_ID}' is not active in Play Console yet."
                )
            }
        }
    }

    private fun queryActivePurchases() {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                purchases.forEach { handlePurchase(it) }
            }
        }
    }

    fun launchSubscriptionFlow(activity: Activity): Boolean {
        val details = cachedProductDetails ?: run {
            _state.value = _state.value.copy(
                statusMessage = "Create & activate '${VyroConstants.PREMIUM_PRODUCT_ID}' in Play Console first."
            )
            return false
        }
        val offerToken = details.subscriptionOfferDetails?.firstOrNull()?.offerToken ?: return false
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offerToken)
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()
        val res = billingClient.launchBillingFlow(activity, flowParams)
        return res.responseCode == BillingClient.BillingResponseCode.OK
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases?.forEach { handlePurchase(it) }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _state.value = _state.value.copy(statusMessage = "Purchase canceled.")
            }
            else -> {
                _state.value = _state.value.copy(statusMessage = "Billing error: ${result.debugMessage}")
            }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return
        val productId = purchase.products.firstOrNull() ?: return
        if (!purchase.isAcknowledged) {
            val ackParams = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            billingClient.acknowledgePurchase(ackParams) { ackResult ->
                if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    _state.value = _state.value.copy(isSubscribed = true, statusMessage = "VYRO Premium active via Google Play.")
                    onVerifiedSubscriptionToken(purchase.purchaseToken, productId)
                }
            }
        } else {
            _state.value = _state.value.copy(isSubscribed = true, statusMessage = "VYRO Premium active via Google Play.")
            onVerifiedSubscriptionToken(purchase.purchaseToken, productId)
        }
    }

    fun endConnection() {
        billingClient.endConnection()
    }
}
