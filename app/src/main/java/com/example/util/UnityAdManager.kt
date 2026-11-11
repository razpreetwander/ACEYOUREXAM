package com.example.util

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsShowOptions

object UnityAdManager : Application.ActivityLifecycleCallbacks, DefaultLifecycleObserver {

    private const val TAG = "UnityAdManager"
    const val GAME_ID = "800433592"
    const val REWARDED_ID = "BP_Rewarded_Android"
    const val INTERSTITIAL_ID = "BP_Interstitial_Android"
    const val TEST_MODE = false // Real Ads

    @Volatile
    private var isRewardedLoaded = false
    @Volatile
    private var isInterstitialLoaded = false
    @Volatile
    private var isShowingAd = false
    @Volatile
    private var isInitializing = false
    @Volatile
    var lastInitError: String? = null
        private set
    @Volatile
    var lastRewardedLoadError: String? = null
        private set

    private var currentActivity: Activity? = null
    private var isFirstLaunch = true
    private val mainHandler by lazy {
        try {
            Handler(Looper.getMainLooper())
        } catch (_: Throwable) {
            Handler(Looper.myLooper() ?: Looper.getMainLooper())
        }
    }
    private var appContext: Application? = null

    val isRewardedReady: Boolean get() = isRewardedLoaded
    val isInterstitialReady: Boolean get() = isInterstitialLoaded
    val isSdkInitialized: Boolean get() = UnityAds.isInitialized

    fun init(application: Application) {
        appContext = application
        try {
            application.registerActivityLifecycleCallbacks(this)
            ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        } catch (e: Throwable) {
            Log.w(TAG, "Lifecycle observer notice: ${e.message}")
        }

        initializeUnityAds(application)
    }

    private fun initializeUnityAds(application: Application) {
        if (UnityAds.isInitialized) {
            Log.d(TAG, "Unity Ads already initialized.")
            loadRewardedAd()
            loadInterstitialAd()
            return
        }

        if (isInitializing) {
            Log.d(TAG, "Unity Ads is already initializing...")
            return
        }

        isInitializing = true
        lastInitError = null
        Log.d(TAG, "Initializing Unity Ads SDK: Game ID = $GAME_ID, Test Mode = $TEST_MODE")

        try {
            UnityAds.initialize(
                application.applicationContext,
                GAME_ID,
                TEST_MODE,
                object : IUnityAdsInitializationListener {
                    override fun onInitializationComplete() {
                        isInitializing = false
                        lastInitError = null
                        Log.d(TAG, "✅ Unity Ads initialization COMPLETED successfully.")
                        loadRewardedAd()
                        loadInterstitialAd()
                    }

                    override fun onInitializationFailed(error: UnityAds.UnityAdsInitializationError?, message: String?) {
                        isInitializing = false
                        lastInitError = "Init failed ($error): $message"
                        Log.e(TAG, "❌ Unity Ads initialization FAILED: $error - $message")
                        // Background retry after 10 seconds
                        mainHandler.postDelayed({
                            appContext?.let { initializeUnityAds(it) }
                        }, 10_000)
                    }
                }
            )
        } catch (e: Throwable) {
            isInitializing = false
            lastInitError = "Init exception: ${e.message}"
            Log.e(TAG, "Exception in UnityAds.initialize: ${e.message}", e)
        }
    }

    // --- 1. REWARDED AD (Background Preloader) ---
    fun loadRewardedAd(onComplete: ((Boolean) -> Unit)? = null) {
        if (!UnityAds.isInitialized) {
            Log.d(TAG, "Unity Ads not initialized yet, requesting init before load...")
            appContext?.let { initializeUnityAds(it) }
            onComplete?.invoke(false)
            return
        }

        Log.d(TAG, "Requesting Unity Rewarded Ad load ($REWARDED_ID)...")
        UnityAds.load(REWARDED_ID, object : IUnityAdsLoadListener {
            override fun onUnityAdsAdLoaded(placementId: String?) {
                isRewardedLoaded = true
                lastRewardedLoadError = null
                Log.d(TAG, "✅ Unity Rewarded Ad LOADED successfully: $placementId")
                mainHandler.post { onComplete?.invoke(true) }
            }

            override fun onUnityAdsFailedToLoad(
                placementId: String?,
                error: UnityAds.UnityAdsLoadError?,
                message: String?
            ) {
                isRewardedLoaded = false
                val errStr = "Error: ${error?.name ?: "UNKNOWN"}, Msg: ${message ?: "No Fill / Unavailable"}"
                lastRewardedLoadError = errStr
                Log.w(TAG, "⚠️ Unity Rewarded Ad FAILED to load ($placementId): $errStr")
                mainHandler.post { onComplete?.invoke(false) }

                // Schedule background retry after 15 seconds
                mainHandler.postDelayed({
                    if (!isRewardedLoaded && !isShowingAd) {
                        loadRewardedAd()
                    }
                }, 15_000)
            }
        })
    }

    /**
     * Seamless Test Access with Unity Ads:
     * 1. If ad is preloaded in memory -> Plays the video ad immediately.
     * 2. If ad is NOT ready / failed / adMarkup issue -> Launches the test DIRECTLY with zero blocking, zero popups!
     * 3. Continuously requests background preloading so future test attempts play ads when filled.
     */
    fun showRewardedAdToStartTest(activity: Activity, onRewardGrantedLaunchTest: () -> Unit) {
        if (isShowingAd) {
            onRewardGrantedLaunchTest()
            return
        }

        if (isRewardedLoaded) {
            isShowingAd = true
            Log.d(TAG, "Showing Unity Rewarded Ad ($REWARDED_ID)...")

            UnityAds.show(activity, REWARDED_ID, UnityAdsShowOptions(), object : IUnityAdsShowListener {
                override fun onUnityAdsShowComplete(placementId: String?, state: UnityAds.UnityAdsShowCompletionState?) {
                    isShowingAd = false
                    isRewardedLoaded = false
                    Log.d(TAG, "Unity Rewarded Ad show completed with state: $state")
                    loadRewardedAd() // Preload next ad

                    if (state == UnityAds.UnityAdsShowCompletionState.COMPLETED) {
                        onRewardGrantedLaunchTest()
                    } else {
                        Toast.makeText(activity, "टेस्ट शुरू करने के लिए पूरा विज्ञापन देखना ज़रूरी है।", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onUnityAdsShowFailure(placementId: String?, error: UnityAds.UnityAdsShowError?, message: String?) {
                    isShowingAd = false
                    isRewardedLoaded = false
                    Log.w(TAG, "Unity Rewarded Ad show failure: $error, message: $message")
                    loadRewardedAd()
                    // If playback fails, direct test access
                    onRewardGrantedLaunchTest()
                }

                override fun onUnityAdsShowStart(placementId: String?) {
                    Log.d(TAG, "Unity Rewarded Ad show started: $placementId")
                }

                override fun onUnityAdsShowClick(placementId: String?) {
                    Log.d(TAG, "Unity Rewarded Ad clicked: $placementId")
                }
            })
        } else {
            // Ad is not loaded in memory right now:
            // 1. Trigger background load for future attempts
            loadRewardedAd()
            // 2. Direct test access immediately! No blocking dialogs or popups!
            Log.d(TAG, "Rewarded Ad not ready in memory -> Direct test access granted.")
            onRewardGrantedLaunchTest()
        }
    }

    // --- 2. INTERSTITIAL AD (5-Sec Skippable) ---
    fun loadInterstitialAd() {
        if (!UnityAds.isInitialized) return

        Log.d(TAG, "Requesting Unity Interstitial Ad load ($INTERSTITIAL_ID)...")
        UnityAds.load(INTERSTITIAL_ID, object : IUnityAdsLoadListener {
            override fun onUnityAdsAdLoaded(placementId: String?) {
                isInterstitialLoaded = true
                Log.d(TAG, "✅ Unity Interstitial Ad loaded: $placementId")
            }

            override fun onUnityAdsFailedToLoad(placementId: String?, error: UnityAds.UnityAdsLoadError?, message: String?) {
                isInterstitialLoaded = false
                Log.w(TAG, "⚠️ Unity Interstitial Ad failed to load: $placementId, error: $error, message: $message")
            }
        })
    }

    fun showInterstitialAd(activity: Activity, onAdClosed: () -> Unit = {}) {
        if (isInterstitialLoaded && !isShowingAd) {
            isShowingAd = true
            Log.d(TAG, "Showing Unity Interstitial Ad ($INTERSTITIAL_ID)...")
            UnityAds.show(activity, INTERSTITIAL_ID, UnityAdsShowOptions(), object : IUnityAdsShowListener {
                override fun onUnityAdsShowComplete(placementId: String?, state: UnityAds.UnityAdsShowCompletionState?) {
                    isShowingAd = false
                    isInterstitialLoaded = false
                    Log.d(TAG, "Unity Interstitial Ad completed: $state")
                    loadInterstitialAd()
                    onAdClosed()
                }

                override fun onUnityAdsShowFailure(placementId: String?, error: UnityAds.UnityAdsShowError?, message: String?) {
                    isShowingAd = false
                    isInterstitialLoaded = false
                    Log.w(TAG, "Unity Interstitial Ad failure: $error, message: $message")
                    loadInterstitialAd()
                    onAdClosed()
                }

                override fun onUnityAdsShowStart(placementId: String?) {
                    Log.d(TAG, "Unity Interstitial Ad started: $placementId")
                }

                override fun onUnityAdsShowClick(placementId: String?) {
                    Log.d(TAG, "Unity Interstitial Ad clicked: $placementId")
                }
            })
        } else {
            loadInterstitialAd()
            onAdClosed()
        }
    }

    // --- 3. APP RE-OPEN AD (Triggered ONLY when returning from background) ---
    override fun onStart(owner: LifecycleOwner) {
        super.onStart(owner)
        if (isFirstLaunch) {
            isFirstLaunch = false
        } else {
            currentActivity?.let { activity ->
                if (!isShowingAd) {
                    Log.d(TAG, "App returned from background -> Showing Interstitial Ad")
                    showInterstitialAd(activity)
                }
            }
        }
    }

    override fun onActivityResumed(activity: Activity) { currentActivity = activity }
    override fun onActivityStarted(activity: Activity) { currentActivity = activity }
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {
        if (currentActivity == activity) currentActivity = null
    }
}
