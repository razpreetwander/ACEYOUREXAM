package com.example.data

/**
 * Represents a folder or sub-exam item loaded dynamically from Firestore `app_directory`.
 */
data class SubExamItem(
    val id: String,
    val name: String,
    val hindiName: String,
    val iconType: String,
    val description: String = "",
    val fullPath: String = "",
    val firestorePath: String = "",
    val parentPath: String = "",
    val parentName: String = "",
    val sectionType: String = "",
    val depth: Int = 3,
    val pathSegments: List<String> = emptyList(),
    val hasChildren: Boolean = false,
    val subfolderNames: List<String> = emptyList(),
    val order: Int = 0,
    val status: String = "ACTIVE",
    val isLocked: Boolean = false,
    val isPaid: Boolean = false,
    val price: Int = 0,
    val diamondPrice: Int = 0,
    val testCount: Int = 0,
    val isBatchBundle: Boolean = false,
    val hasDemoTests: Boolean = false,
    val allowFreeDemo: Boolean = false,
    val demoTestIds: List<String> = emptyList(),
    val bundleTestIds: List<String> = emptyList(),
    val bundlePrice: Int = price,
    val bundleDiamondPrice: Int = diamondPrice,
    val paymentMode: String = "",
    val allowCash: Boolean = true,
    val allowDiamonds: Boolean = true
) {
    val resolvedPaymentMode: String
        get() = resolvePaymentMode(
            rawPaymentMode = paymentMode,
            allowCash = allowCash,
            allowDiamonds = allowDiamonds,
            priceInr = if (bundlePrice > 0) bundlePrice else price,
            diamondPrice = if (bundleDiamondPrice > 0) bundleDiamondPrice else diamondPrice
        )

    val isCashAllowed: Boolean
        get() = resolvedPaymentMode != "DIAMOND_ONLY"

    val isDiamondsAllowed: Boolean
        get() = resolvedPaymentMode != "CASH_ONLY"

    val effectiveBundlePrice: Int
        get() = if (!isCashAllowed) 0 else if (bundlePrice > 0) bundlePrice else price

    val effectiveBundleDiamondPrice: Int
        get() = if (!isDiamondsAllowed) 0 else if (bundleDiamondPrice > 0) bundleDiamondPrice else diamondPrice

    val hasAnyDemoTests: Boolean
        get() = hasDemoTests || allowFreeDemo || demoTestIds.isNotEmpty()
}



