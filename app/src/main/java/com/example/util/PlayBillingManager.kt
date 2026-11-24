package com.example.util

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.android.billingclient.api.*
import com.example.data.AppRepository
import com.example.data.DiamondPackage
import com.example.data.ValidityPlan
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
 * 2. Product querying for Test Series Validity Plans (plan_1_month, plan_3_months, plan_6_months, plan_12_months, plan_lifetime)
 * 3. Launching native Google Play billing flow (UPI, GPay, Card, Netbanking)
 * 4. Consuming in-app purchases and crediting diamonds or unlocking test series in AppRepository & Firestore
 * 5. Restoring purchases for users when reinstalling or changing phones
 */
object PlayBillingManager : PurchasesUpdatedListener {

    private const val TAG = "PlayBillingManager"

    // Diamond Product IDs configured in Google Play Console (matching DiamondPackage ids)
    const val PRODUCT_PACK_1 = "pack_1"   // 100 Diamonds (₹49)
    const val PRODUCT_PACK_2 = "pack_2"   // 250 Diamonds (₹99)
    const val PRODUCT_PACK_3 = "pack_3"   // 600 Diamonds (₹199)
    const val PRODUCT_PACK_4 = "pack_4"   // 1500 Diamonds (₹499)

    // Test Series Validity Plan Product IDs configured in Google Play Console
    const val PRODUCT_PLAN_1_MONTH = "plan_1_month"       // 1 Month Access
    const val PRODUCT_PLAN_3_MONTHS = "plan_3_months"     // 3 Months Access
    const val PRODUCT_PLAN_6_MONTHS = "plan_6_months"     // 6 Months Access
    const val PRODUCT_PLAN_12_MONTHS = "plan_12_months"   // 12 Months (1 Year) Access
    const val PRODUCT_PLAN_LIFETIME = "plan_lifetime"     // Lifetime Access

    val ALL_DIAMOND_PRODUCT_IDS = listOf(
        PRODUCT_PACK_1,
        PRODUCT_PACK_2,
        PRODUCT_PACK_3,
        PRODUCT_PACK_4
    )

    val ALL_SERIES_PRODUCT_IDS = listOf(
        PRODUCT_PLAN_1_MONTH,
        PRODUCT_PLAN_3_MONTHS,
        PRODUCT_PLAN_6_MONTHS,
        PRODUCT_PLAN_12_MONTHS,
        PRODUCT_PLAN_LIFETIME
    )

    val ALL_PRODUCT_IDS = ALL_DIAMOND_PRODUCT_IDS + ALL_SERIES_PRODUCT_IDS

    data class PendingSeriesPurchase(
        val testId: String,
        val bundleTestIds: List<String>,
        val bundleFolderId: String,
        val bundleFolderPath: String,
        val plan: ValidityPlan,
        val priceInr: Int
    )

    @Volatile
    private var billingClient: BillingClient? = null

    @Volatile
    private var repository: AppRepository? = null

    @Volatile
    private var pendingSeriesPurchase: PendingSeriesPurchase? = null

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

        val productList = ALL_PRODUCT_IDS.map { productId ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(productId)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        client.queryProductDetailsAsync(params) { billingResult, queryProductDetailsResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val list = queryProductDetailsResult.productDetailsList ?: emptyList()
                val map = list.associateBy { it.productId }
                _productDetailsMap.value = map
                Log.d(TAG, "Successfully loaded ${map.size} products from Google Play Console.")
            } else {
                Log.w(TAG, "Failed to load product details: ${billingResult.debugMessage}")
            }
        }
    }

    /**
     * Launch purchase flow for a DiamondPackage (used for cosmetics/dino/emojis)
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

    /**
     * Launch purchase flow for Test Series / Folder Bundle in Rupees (₹) via Google Play Billing
     */
    fun launchSeriesPurchase(
        activity: Activity,
        plan: ValidityPlan,
        testId: String,
        priceInr: Int,
        bundleTestIds: List<String> = emptyList(),
        bundleFolderId: String = "",
        bundleFolderPath: String = "",
        onComplete: (Boolean, String) -> Unit
    ) {
        activePurchaseCallback = onComplete
        val client = billingClient

        if (client == null || !_isConnected.value) {
            startConnection {
                launchSeriesPurchase(
                    activity = activity,
                    plan = plan,
                    testId = testId,
                    priceInr = priceInr,
                    bundleTestIds = bundleTestIds,
                    bundleFolderId = bundleFolderId,
                    bundleFolderPath = bundleFolderPath,
                    onComplete = onComplete
                )
            }
            return
        }

        val productId = when (plan) {
            ValidityPlan.ONE_MONTH -> PRODUCT_PLAN_1_MONTH
            ValidityPlan.THREE_MONTHS -> PRODUCT_PLAN_3_MONTHS
            ValidityPlan.SIX_MONTHS -> PRODUCT_PLAN_6_MONTHS
            ValidityPlan.TWELVE_MONTHS -> PRODUCT_PLAN_12_MONTHS
            ValidityPlan.LIFETIME -> PRODUCT_PLAN_LIFETIME
        }

        val details = _productDetailsMap.value[productId]
        if (details == null) {
            queryProducts()
            onComplete(false, "Google Play product '$productId' not ready. Please ensure in-app product '$productId' is active in Google Play Console.")
            return
        }

        pendingSeriesPurchase = PendingSeriesPurchase(
            testId = testId,
            bundleTestIds = bundleTestIds,
            bundleFolderId = bundleFolderId,
            bundleFolderPath = bundleFolderPath,
            plan = plan,
            priceInr = priceInr
        )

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
            pendingSeriesPurchase = null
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

            val consumeParams = ConsumeParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()

            client.consumeAsync(consumeParams) { result, _ ->
                mainScope.launch {
                    if (productId in ALL_DIAMOND_PRODUCT_IDS) {
                        val diamondsToAdd = when (productId) {
                            PRODUCT_PACK_1 -> 100
                            PRODUCT_PACK_2 -> 250
                            PRODUCT_PACK_3 -> 600
                            PRODUCT_PACK_4 -> 1500
                            else -> 100
                        }
                        repository?.addDiamonds(diamondsToAdd)
                        notifyCallback(true, "🎉 Payment Successful! $diamondsToAdd Diamonds added to your wallet!")
                    } else if (productId in ALL_SERIES_PRODUCT_IDS || productId.startsWith("plan_")) {
                        val pending = pendingSeriesPurchase
                        val plan = when (productId) {
                            PRODUCT_PLAN_1_MONTH -> ValidityPlan.ONE_MONTH
                            PRODUCT_PLAN_3_MONTHS -> ValidityPlan.THREE_MONTHS
                            PRODUCT_PLAN_6_MONTHS -> ValidityPlan.SIX_MONTHS
                            PRODUCT_PLAN_12_MONTHS -> ValidityPlan.TWELVE_MONTHS
                            PRODUCT_PLAN_LIFETIME -> ValidityPlan.LIFETIME
                            else -> pending?.plan ?: ValidityPlan.TWELVE_MONTHS
                        }
                        val expiryMillis = pending?.plan?.calculateExpiryMillis() ?: plan.calculateExpiryMillis()
                        val testId = pending?.testId.orEmpty()
                        val pricePaid = pending?.priceInr ?: 0
                        val bundleTestIds = pending?.bundleTestIds ?: emptyList()
                        val bundleFolderId = pending?.bundleFolderId ?: ""
                        val bundleFolderPath = pending?.bundleFolderPath ?: ""

                        if (testId.isNotBlank() || bundleFolderId.isNotBlank()) {
                            repository?.unlockTestPurchase(
                                testId = testId,
                                price = pricePaid,
                                bundleTestIds = bundleTestIds,
                                bundleFolderId = bundleFolderId,
                                bundleFolderPath = bundleFolderPath,
                                expiryMillis = expiryMillis
                            )
                        }
                        notifyCallback(true, "🎉 Payment Successful! Test Series Unlocked (${plan.label})")
                        pendingSeriesPurchase = null
                    } else {
                        notifyCallback(true, "🎉 Payment Successful!")
                    }
                }
            }
        } else if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
            notifyCallback(true, "Payment is pending (e.g. UPI approval / cash). Access will be activated upon completion.")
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
