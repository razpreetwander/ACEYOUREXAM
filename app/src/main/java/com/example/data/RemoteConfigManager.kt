package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight Firebase Remote Config wrapper (free Spark plan, 0 Firestore reads).
 * Allows updating banners, feature flags, and promo messages without an app update.
 */
object RemoteConfigManager {
    private val _homePromoBanner = MutableStateFlow("")
    val homePromoBanner: StateFlow<String> = _homePromoBanner.asStateFlow()

    private val _globalCalculatorOverride = MutableStateFlow(false)
    val globalCalculatorOverride: StateFlow<Boolean> = _globalCalculatorOverride.asStateFlow()

    private val _minSupportedVersionCode = MutableStateFlow(1L)
    val minSupportedVersionCode: StateFlow<Long> = _minSupportedVersionCode.asStateFlow()

    fun initAndFetch() {
        try {
            val rc = Firebase.remoteConfig
            val configSettings = remoteConfigSettings {
                minimumFetchIntervalInSeconds = 3600L // 1 hour cache
            }
            rc.setConfigSettingsAsync(configSettings)
            rc.setDefaultsAsync(
                mapOf(
                    "home_promo_banner" to "",
                    "global_calculator_override" to false,
                    "min_supported_version_code" to 1L
                )
            )
            refreshValuesFromCache()
            rc.fetchAndActivate().addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    refreshValuesFromCache()
                }
            }
        } catch (_: Throwable) {}
    }

    private fun refreshValuesFromCache() {
        try {
            val rc = Firebase.remoteConfig
            _homePromoBanner.value = rc.getString("home_promo_banner").trim()
            _globalCalculatorOverride.value = rc.getBoolean("global_calculator_override")
            _minSupportedVersionCode.value = rc.getLong("min_supported_version_code")
        } catch (_: Throwable) {}
    }
}
