package com.example.util

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import java.util.Date

/**
 * AdMob Manager handling:
 * 1. Rewarded Ad (To unlock / start tests)
 * 2. Interstitial Ad (Shown when closing/finishing a test)
 * 3. App Open Ad (Shown when app opens or returns to foreground)
 */
object AdMobManager : Application.ActivityLifecycleCallbacks {
    private const val TAG = "AdMobManager"

    // =========================================================================
    // ADMOB REVENUE & ENVIRONMENT CONFIGURATION
    // Set IS_PRODUCTION_ADS = true when deploying to Google Play Store.
    // Note: When switching to true, also update com.google.android.gms.ads.APPLICATION_ID
    // in AndroidManifest.xml to your PRODUCTION_ADMOB_APP_ID.
    // =========================================================================
    const val IS_PRODUCTION_ADS = false

    // Production AdMob App ID & Ad Unit IDs (From Google AdMob Console)
    const val PRODUCTION_ADMOB_APP_ID = "ca-app-pub-XXXXXXXXXXXXXXXX~XXXXXXXXXX"
    const val PRODUCTION_REWARDED_AD_UNIT_ID = "ca-app-pub-XXXXXXXXXXXXXXXX/XXXXXXXXXX"
    const val PRODUCTION_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-XXXXXXXXXXXXXXXX/XXXXXXXXXX"
    const val PRODUCTION_APP_OPEN_AD_UNIT_ID = "ca-app-pub-XXXXXXXXXXXXXXXX/XXXXXXXXXX"

    // Official Google Test IDs (Safe for local development & store review testing)
    const val TEST_ADMOB_APP_ID = "ca-app-pub-3940256099942544~3347511713"
    const val TEST_REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"
    const val TEST_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"
    const val TEST_APP_OPEN_AD_UNIT_ID = "ca-app-pub-3940256099942544/9257390325"

    // Dynamic getters that resolve active Ad Unit ID based on IS_PRODUCTION_ADS flag
    val REWARDED_AD_UNIT_ID: String
        get() = if (IS_PRODUCTION_ADS) PRODUCTION_REWARDED_AD_UNIT_ID else TEST_REWARDED_AD_UNIT_ID

    val INTERSTITIAL_AD_UNIT_ID: String
        get() = if (IS_PRODUCTION_ADS) PRODUCTION_INTERSTITIAL_AD_UNIT_ID else TEST_INTERSTITIAL_AD_UNIT_ID

    val APP_OPEN_AD_UNIT_ID: String
        get() = if (IS_PRODUCTION_ADS) PRODUCTION_APP_OPEN_AD_UNIT_ID else TEST_APP_OPEN_AD_UNIT_ID

    private var currentActivity: Activity? = null
    private var isInitialized = false
    private var runningActivitiesCount = 0
    private var hasAppEverBeenBackgrounded = false

    // Ads references
    private var rewardedAd: RewardedAd? = null
    private var isLoadingRewarded = false

    private var interstitialAd: InterstitialAd? = null
    private var isLoadingInterstitial = false

    private var appOpenAd: AppOpenAd? = null
    private var isLoadingAppOpen = false
    private var appOpenLoadTime: Long = 0
    private var isShowingAppOpenAd = false

    fun initialize(application: Application) {
        if (isInitialized) return
        isInitialized = true

        application.registerActivityLifecycleCallbacks(this)

        Thread {
            try {
                MobileAds.disableMediationAdapterInitialization(application)
            } catch (_: Throwable) {}

            if (!IS_PRODUCTION_ADS) {
                try {
                    val requestConfiguration = com.google.android.gms.ads.RequestConfiguration.Builder()
                        .setTestDeviceIds(listOf(AdRequest.DEVICE_ID_EMULATOR))
                        .build()
                    MobileAds.setRequestConfiguration(requestConfiguration)
                } catch (e: Exception) {
                    Log.w(TAG, "RequestConfiguration notice: ${e.message}")
                }
            }

            try {
                MobileAds.initialize(application) {
                    Log.d(TAG, "AdMob MobileAds initialized")
                }
            } catch (e: Throwable) {
                Log.w(TAG, "MobileAds initialization notice: ${e.message}")
            }
        }.start()
    }

    // ----------------- REWARDED AD (Test Unlock) -----------------

    fun loadRewardedAd(context: Context) {
        if (rewardedAd != null || isLoadingRewarded) return
        isLoadingRewarded = true
        try {
            val adRequest = AdRequest.Builder().build()
            RewardedAd.load(
                context,
                REWARDED_AD_UNIT_ID,
                adRequest,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewardedAd = ad
                        isLoadingRewarded = false
                        Log.d(TAG, "Rewarded ad loaded successfully")
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        rewardedAd = null
                        isLoadingRewarded = false
                        Log.w(TAG, "Rewarded ad failed to load: ${error.message}")
                    }
                }
            )
        } catch (e: Throwable) {
            rewardedAd = null
            isLoadingRewarded = false
            Log.w(TAG, "RewardedAd.load error: ${e.message}")
        }
    }

    fun showRewardedAd(activity: Activity, onUnlocked: () -> Unit) {
        val safeUnlock: () -> Unit = {
            if (!activity.isFinishing && !activity.isDestroyed) {
                activity.runOnUiThread {
                    try {
                        onUnlocked()
                    } catch (e: Throwable) {
                        Log.e(TAG, "Error in onUnlocked callback: ${e.message}", e)
                    }
                }
            } else {
                try {
                    onUnlocked()
                } catch (e: Throwable) {
                    Log.e(TAG, "Error in onUnlocked callback: ${e.message}", e)
                }
            }
        }

        val ad = rewardedAd
        if (ad != null && !activity.isFinishing && !activity.isDestroyed) {
            try {
                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() {
                        rewardedAd = null
                        loadRewardedAd(activity.applicationContext)
                        safeUnlock()
                    }

                    override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                        rewardedAd = null
                        loadRewardedAd(activity.applicationContext)
                        safeUnlock()
                    }
                }
                ad.show(activity) {
                    Log.d(TAG, "User earned reward: unlock test")
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Exception showing rewarded ad: ${e.message}")
                rewardedAd = null
                safeUnlock()
            }
        } else {
            // Ad not ready yet, grant access directly so user flow is not interrupted
            Log.d(TAG, "Rewarded ad was not ready, proceeding directly")
            try {
                loadRewardedAd(activity.applicationContext)
            } catch (_: Throwable) {}
            safeUnlock()
        }
    }

    // ----------------- INTERSTITIAL AD (Test Close) -----------------

    fun loadInterstitialAd(context: Context) {
        if (interstitialAd != null || isLoadingInterstitial) return
        isLoadingInterstitial = true
        try {
            val adRequest = AdRequest.Builder().build()
            InterstitialAd.load(
                context,
                INTERSTITIAL_AD_UNIT_ID,
                adRequest,
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        interstitialAd = ad
                        isLoadingInterstitial = false
                        Log.d(TAG, "Interstitial ad loaded")
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        interstitialAd = null
                        isLoadingInterstitial = false
                        Log.w(TAG, "Interstitial ad failed to load: ${error.message}")
                    }
                }
            )
        } catch (e: Throwable) {
            interstitialAd = null
            isLoadingInterstitial = false
            Log.w(TAG, "InterstitialAd.load error: ${e.message}")
        }
    }

    fun showInterstitialAd(activity: Activity, onClosed: () -> Unit) {
        val safeClose: () -> Unit = {
            if (!activity.isFinishing && !activity.isDestroyed) {
                activity.runOnUiThread {
                    try {
                        onClosed()
                    } catch (e: Throwable) {
                        Log.e(TAG, "Error in onClosed callback: ${e.message}", e)
                    }
                }
            } else {
                try {
                    onClosed()
                } catch (e: Throwable) {
                    Log.e(TAG, "Error in onClosed callback: ${e.message}", e)
                }
            }
        }

        val ad = interstitialAd
        if (ad != null && !activity.isFinishing && !activity.isDestroyed) {
            try {
                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() {
                        interstitialAd = null
                        loadInterstitialAd(activity.applicationContext)
                        safeClose()
                    }

                    override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                        interstitialAd = null
                        loadInterstitialAd(activity.applicationContext)
                        safeClose()
                    }
                }
                ad.show(activity)
            } catch (e: Throwable) {
                Log.w(TAG, "Exception showing interstitial ad: ${e.message}")
                interstitialAd = null
                safeClose()
            }
        } else {
            try {
                loadInterstitialAd(activity.applicationContext)
            } catch (_: Throwable) {}
            safeClose()
        }
    }

    // ----------------- APP OPEN AD (On App Open / Foreground) -----------------

    private fun isAppOpenAdAvailable(): Boolean {
        val wasLoadedRecently = (Date().time - appOpenLoadTime) < 4 * 3600 * 1000 // 4 hours valid
        return appOpenAd != null && wasLoadedRecently
    }

    fun loadAppOpenAd(context: Context) {
        if (isAppOpenAdAvailable() || isLoadingAppOpen) return
        isLoadingAppOpen = true
        try {
            val adRequest = AdRequest.Builder().build()
            AppOpenAd.load(
                context,
                APP_OPEN_AD_UNIT_ID,
                adRequest,
                object : AppOpenAd.AppOpenAdLoadCallback() {
                    override fun onAdLoaded(ad: AppOpenAd) {
                        appOpenAd = ad
                        isLoadingAppOpen = false
                        appOpenLoadTime = Date().time
                        Log.d(TAG, "App Open Ad loaded successfully")
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        appOpenAd = null
                        isLoadingAppOpen = false
                        Log.w(TAG, "App Open Ad failed to load: ${error.message}")
                    }
                }
            )
        } catch (e: Throwable) {
            appOpenAd = null
            isLoadingAppOpen = false
            Log.w(TAG, "AppOpenAd.load error: ${e.message}")
        }
    }

    fun showAppOpenAdIfAvailable(activity: Activity) {
        if (isShowingAppOpenAd || activity.isFinishing || activity.isDestroyed) return

        if (!isAppOpenAdAvailable()) {
            try {
                loadAppOpenAd(activity.applicationContext)
            } catch (_: Throwable) {}
            return
        }

        try {
            appOpenAd?.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    appOpenAd = null
                    isShowingAppOpenAd = false
                    try {
                        loadAppOpenAd(activity.applicationContext)
                    } catch (_: Throwable) {}
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    appOpenAd = null
                    isShowingAppOpenAd = false
                    try {
                        loadAppOpenAd(activity.applicationContext)
                    } catch (_: Throwable) {}
                }

                override fun onAdShowedFullScreenContent() {
                    isShowingAppOpenAd = true
                }
            }
            isShowingAppOpenAd = true
            appOpenAd?.show(activity)
        } catch (e: Throwable) {
            Log.w(TAG, "Exception showing AppOpenAd: ${e.message}")
            isShowingAppOpenAd = false
            appOpenAd = null
        }
    }

    // Activity Lifecycle Callbacks
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {
        currentActivity = activity
        val isAdActivity = activity.javaClass.name.contains("AdActivity") || activity.javaClass.name.contains("google")
        if (!isAdActivity && runningActivitiesCount == 0 && hasAppEverBeenBackgrounded) {
            hasAppEverBeenBackgrounded = false
            showAppOpenAdIfAvailable(activity)
        }
        runningActivitiesCount++
    }
    override fun onActivityResumed(activity: Activity) {
        currentActivity = activity
    }
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {
        runningActivitiesCount--
        val isAdActivity = activity.javaClass.name.contains("AdActivity") || activity.javaClass.name.contains("google")
        if (runningActivitiesCount <= 0 && !isAdActivity) {
            hasAppEverBeenBackgrounded = true
        }
    }
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {
        if (currentActivity == activity) {
            currentActivity = null
        }
    }
}
