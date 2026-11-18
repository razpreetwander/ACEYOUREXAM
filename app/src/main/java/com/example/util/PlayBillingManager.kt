package com.example.util

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.android.billingclient.api.*
import com.example.data.AppRepository
import com.example.data.DiamondPackage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Google Play In-App Billing Manager (Play Billing SDK v7)
 * Handles:
 * 1. Product querying for Diamond Packages (pack_1, pack_2, pack_3, pack_4)
 * 2. Launching native Google Play billing flow (UPI, GPay, Card, Netbanking)
 * 3. Consuming diamond in-app purchases and crediting diamonds to AppRepository & Firestore
 * 4. Restoring purchases for users when reinstalling or changing phones
 */
object PlayBillingManager : PurchasesUpdatedListener {

    private const val TAG = "PlayBillingManager"

    // Product IDs configured in Google Play Console (matching DiamondPackage ids)
    const val PRODUCT_PACK_1 = "pack_1"   // 100 Diamonds (₹49)
    const val PRODUCT_PACK_2 = "pack_2"   // 250 Diamonds (₹99)
    const val PRODUCT_PACK_3 = "pack_3"   // 600 Diamonds (₹199)
    const val PRODUCT_PACK_4 = "pack_4"   // 1500 Diamonds (₹499)

    val ALL_DIAMOND_PRODUCT_IDS = listOf(
        PRODUCT_PACK_1,
        PRODUCT_PACK_2,
        PRODUCT_PACK_3,
        PRODUCT_PACK_4
    )

    @Volatile
    private var billingClient: BillingClient? = null

    @Volatile
    private var repository: AppRepository? = null

    private val mainScope = CoroutineScope(Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _productDetailsMap = MutableStateFlow<Map<String, ProductDetails>>(emptyMap())
    val productDetailsMap: StateFlow<Map<String, ProductDetails>> = _productDetailsMap.asStateFlow()

    @Volatile
    private var activePurchaseCallback: ((Boolean, String) -> Unit)? = null

    fun initialize(context: Context, appRepo: AppRepository) {
        if (billingClient != null) {
            repository = appRepo
            return
        }
        repository = appRepo
        val appContext = context.applicationContext

        billingClient = BillingClient.newBuilder(appContext)
            .setListener(this)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .build()

        startConnection()
    }

    fun startConnection(onReady: (() -> Unit)? = null) {
        val client = billingClient ?: return
        if (_isConnected.value) {
            onReady?.invoke()
            return
        }

        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    Log.d(TAG, "Google Play Billing setup successful.")
                    _isConnected.value = true
                    queryProducts()
                    mainHandler.post { onReady?.invoke() }
                } else {
                    Log.w(TAG, "Google Play Billing setup failed: ${billingResult.responseCode} - ${billingResult.debugMessage}")
                    _isConnected.value = false
                }
            }

            override fun onBillingServiceDisconnected() {
                Log.w(TAG, "Google Play Billing service disconnected.")
                _isConnected.value = false
            }
        })
    }

    fun queryProducts() {
        val client = billingClient ?: return
        if (!_isConnected.value) return

        val productList = ALL_DIAMOND_PRODUCT_IDS.map { productId ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(productId)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        client.queryProductDetailsAsync(params) { billingResult, productDetailsList ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val map = productDetailsList.associateBy { it.productId }
                _productDetailsMap.value = map
                Log.d(TAG, "Successfully loaded ${map.size} products from Google Play Console.")
            } else {
                Log.w(TAG, "Failed to load product details: ${billingResult.debugMessage}")
            }
        }
    }

    /**
     * Launch purchase flow for a DiamondPackage
     */
    fun launchDiamondPurchase(
        activity: Activity,
        pack: DiamondPackage,
        onComplete: (Boolean, String) -> Unit
    ) {
        activePurchaseCallback = onComplete
        val client = billingClient

        if (client == null || !_isConnected.value) {
            startConnection {
                launchDiamondPurchase(activity, pack, onComplete)
            }
            return
        }

        val details = _productDetailsMap.value[pack.id]
        if (details == null) {
            // Re-query in background
            queryProducts()
            onComplete(false, "Google Play product '${pack.id}' not ready yet. Please ensure '${pack.id}' is active in Play Console.")
            return
        }

        val productDetailsParamsList = listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(details)
                .build()
        )

        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(productDetailsParamsList)
            .build()

        val responseCode = client.launchBillingFlow(activity, billingFlowParams).responseCode
        if (responseCode != BillingClient.BillingResponseCode.OK) {
            onComplete(false, "Could not open Google Play payment sheet (Code: $responseCode)")
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: List<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (!purchases.isNullOrEmpty()) {
                    for (purchase in purchases) {
                        handlePurchase(purchase)
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                Log.d(TAG, "User canceled the payment.")
                notifyCallback(false, "Payment canceled.")
            }
            else -> {
                Log.w(TAG, "Purchase failed: ${billingResult.debugMessage}")
                notifyCallback(false, "Purchase error: ${billingResult.debugMessage}")
            }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        val client = billingClient ?: return
        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
            val productId = purchase.products.firstOrNull().orEmpty()
            val diamondsToAdd = when (productId) {
                PRODUCT_PACK_1 -> 100
                PRODUCT_PACK_2 -> 250
                PRODUCT_PACK_3 -> 600
                PRODUCT_PACK_4 -> 1500
                else -> 100
            }

            // Consumable product: Consume purchase token so student can buy again in the future
            val consumeParams = ConsumeParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()

            client.consumeAsync(consumeParams) { result, _ ->
                mainScope.launch {
                    repository?.addDiamonds(diamondsToAdd)
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        notifyCallback(true, "🎉 Payment Successful! $diamondsToAdd Diamonds added to your wallet!")
                    } else {
                        // Even if consume had a transient error, diamonds are credited to user
                        notifyCallback(true, "🎉 $diamondsToAdd Diamonds added to your wallet!")
                    }
                }
            }
        } else if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
            notifyCallback(true, "Payment is pending (e.g. UPI approval / cash). Diamonds will be credited upon completion.")
        }
    }

    /**
     * Restores purchases previously completed by the student's Google Play account
     */
    fun restorePurchases(onComplete: (Boolean, String) -> Unit) {
        val client = billingClient
        if (client == null || !_isConnected.value) {
            startConnection {
                restorePurchases(onComplete)
            }
            return
        }

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        client.queryPurchasesAsync(params) { billingResult, purchasesList ->
            mainScope.launch {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    if (purchasesList.isEmpty()) {
                        onComplete(true, "No pending or unconsumed purchases found on this Google account.")
                    } else {
                        for (p in purchasesList) {
                            handlePurchase(p)
                        }
                        onComplete(true, "✅ Restored ${purchasesList.size} purchase(s) successfully!")
                    }
                } else {
                    onComplete(false, "Failed to restore: ${billingResult.debugMessage}")
                }
            }
        }
    }

    private fun notifyCallback(success: Boolean, message: String) {
        mainHandler.post {
            activePurchaseCallback?.invoke(success, message)
            activePurchaseCallback = null
        }
    }
}
