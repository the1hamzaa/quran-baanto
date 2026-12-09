package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.example.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Manages the permissionary, voluntary server-support ad experience for Quran Baanto.
 *
 * Strict Architecture:
 * - ZERO ads on Quran Reader.
 * - ZERO ads on Home screen.
 * - ZERO banner ads anywhere on distribution pages.
 * - Non-intrusive & permissionary: ONLY asks after creating or joining an online room
 *   if the user would like to watch a brief 30-second sponsored message to help
 *   cover server & database costs.
 * - Plays real Google AdMob Rewarded Ads on physical Android devices.
 * - Falls back to a clean in-app 30-second timer if ads are still loading or network is offline.
 */
object ServerSupportAdManager {

    private const val TAG = "ServerSupportAdManager"
    private const val DEFAULT_TEST_REWARDED_AD_UNIT = "ca-app-pub-3940256099942544/5224354917"

    private val _showServerSupportPrompt = MutableStateFlow(false)
    val showServerSupportPrompt: StateFlow<Boolean> = _showServerSupportPrompt.asStateFlow()

    private val _isAdPlaying = MutableStateFlow(false)
    val isAdPlaying: StateFlow<Boolean> = _isAdPlaying.asStateFlow()

    private val _adCountdownSeconds = MutableStateFlow(30)
    val adCountdownSeconds: StateFlow<Int> = _adCountdownSeconds.asStateFlow()

    private val _showGratitudeDialog = MutableStateFlow(false)
    val showGratitudeDialog: StateFlow<Boolean> = _showGratitudeDialog.asStateFlow()

    private val _pendingRoomName = MutableStateFlow("")
    val pendingRoomName: StateFlow<String> = _pendingRoomName.asStateFlow()

    private val _isRoomCreation = MutableStateFlow(true)
    val isRoomCreation: StateFlow<Boolean> = _isRoomCreation.asStateFlow()

    private var countdownJob: Job? = null
    private var loadedRoomRewardedAd: RewardedAd? = null
    private var loadedFreezeRewardedAd: RewardedAd? = null
    private var isLoadingRoomAd: Boolean = false
    private var isLoadingFreezeAd: Boolean = false
    private var lastAppContext: Context? = null

    // Someone said yes before an ad had finished loading: show it as soon as it arrives (briefly).
    private var waitingActivity: java.lang.ref.WeakReference<Activity>? = null
    private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private const val WAIT_FOR_AD_MS = 8000L

    /** Last load error, for diagnosing "no ads" (e.g. code 3 = no ad to show yet). */
    @Volatile var lastLoadError: String? = null
        private set

    /** True when an ad is loaded and can be shown straight away. */
    fun hasCachedAd(): Boolean = loadedRoomRewardedAd != null || loadedFreezeRewardedAd != null

    /**
     * Preload all Google AdMob Rewarded Ads so they are instantly ready when user prompts occur.
     */
    fun preloadAd(context: Context) {
        val appContext = context.applicationContext
        lastAppContext = appContext
        preloadRoomAd(appContext)
        preloadFreezeAd(appContext)
    }

    /**
     * Preload Rewarded Ad specifically for Online Distribution Rooms & Streak Circles.
     */
    fun preloadRoomAd(context: Context) {
        if (isEmulator()) return
        // Never request ads before consent has been given where it's required (EEA/UK/CH).
        if (!com.google.android.ump.UserMessagingPlatform.getConsentInformation(context).canRequestAds()) return
        val appContext = context.applicationContext
        if (loadedRoomRewardedAd != null || isLoadingRoomAd) return

        isLoadingRoomAd = true
        val adUnitId = BuildConfig.ADMOB_ROOM_REWARDED_AD_UNIT_ID.ifBlank { DEFAULT_TEST_REWARDED_AD_UNIT }
        Log.d(TAG, "AdMob: Preloading Room/Circle Rewarded Ad Unit: $adUnitId")
        val adRequest = AdRequest.Builder().build()

        RewardedAd.load(
            appContext,
            adUnitId,
            adRequest,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    isLoadingRoomAd = false
                    loadedRoomRewardedAd = ad
                    lastLoadError = null
                    Log.d(TAG, "AdMob: Room/Circle RewardedAd successfully cached and ready.")
                    waitingActivity?.get()?.let { activity ->
                        waitingActivity = null
                        mainHandler.removeCallbacksAndMessages(null)
                        showRoomAd(activity)
                    }
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    isLoadingRoomAd = false
                    loadedRoomRewardedAd = null
                    lastLoadError = "${loadAdError.code}: ${loadAdError.message}"
                    Log.w(TAG, "AdMob: Room/Circle RewardedAd failed to load: ${loadAdError.message} (code ${loadAdError.code})")
                    if (waitingActivity != null) {
                        waitingActivity = null
                        mainHandler.removeCallbacksAndMessages(null)
                        showNoAdAvailable()
                    }
                }
            }
        )
    }

    /**
     * Preload Rewarded Ad specifically for Streak Freeze Shield Drops.
     */
    fun preloadFreezeAd(context: Context) {
        if (isEmulator()) return
        // Never request ads before consent has been given where it's required (EEA/UK/CH).
        if (!com.google.android.ump.UserMessagingPlatform.getConsentInformation(context).canRequestAds()) return
        val appContext = context.applicationContext
        if (loadedFreezeRewardedAd != null || isLoadingFreezeAd) return

        isLoadingFreezeAd = true
        val adUnitId = BuildConfig.ADMOB_FREEZE_REWARDED_AD_UNIT_ID.ifBlank { DEFAULT_TEST_REWARDED_AD_UNIT }
        Log.d(TAG, "AdMob: Preloading Streak Freeze Rewarded Ad Unit: $adUnitId")
        val adRequest = AdRequest.Builder().build()

        RewardedAd.load(
            appContext,
            adUnitId,
            adRequest,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    isLoadingFreezeAd = false
                    loadedFreezeRewardedAd = ad
                    Log.d(TAG, "AdMob: Streak Freeze RewardedAd successfully cached and ready.")
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    isLoadingFreezeAd = false
                    loadedFreezeRewardedAd = null
                    Log.w(TAG, "AdMob: Streak Freeze RewardedAd failed to load: ${loadAdError.message} (code ${loadAdError.code})")
                }
            }
        )
    }

    /**
     * Called when an online room is successfully created or joined.
     */
    fun triggerPromptForOnlineRoom(roomName: String, isCreation: Boolean) {
        _pendingRoomName.value = roomName.ifBlank { "Online Khatm Room" }
        _isRoomCreation.value = isCreation
        _showServerSupportPrompt.value = true

        lastAppContext?.let { preloadRoomAd(it) }
    }

    /**
     * User accepted the voluntary prompt: "Yes, I'd love to help support the servers!"
     * Tries to show the real Google AdMob RewardedAd for room/circle support first.
     * If not ready or Activity is not available, falls back to the in-app 30-second player.
     */
    fun acceptVoluntaryAd(context: Context? = null, scope: CoroutineScope) {
        _showServerSupportPrompt.value = false
        val activity = context?.let { findActivity(it) }
        if (activity == null) {
            showNoAdAvailable()
            return
        }
        if (loadedRoomRewardedAd != null || loadedFreezeRewardedAd != null) {
            showRoomAd(activity)
            return
        }
        // Nothing ready yet (common right after install): load now and wait a few seconds for it,
        // instead of going straight to "thank you" without an ad.
        _isAdPlaying.value = true
        waitingActivity = java.lang.ref.WeakReference(activity)
        mainHandler.postDelayed({
            if (waitingActivity != null) {
                waitingActivity = null
                showNoAdAvailable()
            }
        }, WAIT_FOR_AD_MS)
        preloadRoomAd(activity)
        if (!isLoadingRoomAd && loadedRoomRewardedAd == null) {
            // Not allowed to load (no consent yet, or an emulator): stop waiting.
            waitingActivity = null
            mainHandler.removeCallbacksAndMessages(null)
            showNoAdAvailable()
        }
    }

    private fun showRoomAd(activity: Activity) {
        // A RewardedAd can only be shown once, so take it out of the cache as we use it.
        val ad = takeCachedAd(preferRoom = true)
        if (ad == null) {
            showNoAdAvailable()
            return
        }
        _isAdPlaying.value = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                Log.d(TAG, "AdMob: Room/Circle RewardedAd is showing full-screen.")
            }

            override fun onAdDismissedFullScreenContent() {
                Log.d(TAG, "AdMob: Room/Circle RewardedAd was dismissed by user.")
                _lastAdWasShown.value = true
                _showGratitudeDialog.value = true
                preloadAd(activity)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                Log.w(TAG, "AdMob: Room/Circle RewardedAd failed to show: ${adError.message}")
                showNoAdAvailable()
                preloadAd(activity)
            }
        }
        ad.show(activity) { rewardItem ->
            Log.d(TAG, "AdMob: User completed Room/Circle voluntary ad reward: ${rewardItem.type} amount: ${rewardItem.amount}")
        }
    }

    /**
     * Shows a rewarded ad specifically for Streak Freeze Drops or voluntary support.
     */
    fun showRewardedAd(
        activity: Activity,
        onUserEarnedReward: (Boolean) -> Unit,
        onAdDismissed: () -> Unit = {},
        // Called instead of granting the reward when no ad could be shown. Without it, the old
        // behaviour stays: the reward is granted anyway.
        onNoAdAvailable: (() -> Unit)? = null
    ) {
        val ad = takeCachedAd(preferRoom = false)
        if (ad != null) {
            var rewarded = false
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    preloadAd(activity)
                    onUserEarnedReward(rewarded)
                    onAdDismissed()
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    preloadAd(activity)
                    if (onNoAdAvailable != null) {
                        onNoAdAvailable()
                    } else {
                        // Grant reward on display failure so user is never penalized
                        onUserEarnedReward(true)
                    }
                    onAdDismissed()
                }
            }
            ad.show(activity) { _ ->
                rewarded = true
            }
        } else {
            preloadAd(activity)
            if (onNoAdAvailable != null) {
                onNoAdAvailable()
            } else {
                // If ad is buffering or in unit tests, grant reward so flow continues seamlessly
                onUserEarnedReward(true)
            }
            onAdDismissed()
        }
    }

    /**
     * Backwards-compatible overload for callers without context.
     */
    fun acceptVoluntaryAd(scope: CoroutineScope) {
        acceptVoluntaryAd(lastAppContext, scope)
    }

    private fun takeCachedAd(preferRoom: Boolean): RewardedAd? {
        val ad = if (preferRoom) loadedRoomRewardedAd ?: loadedFreezeRewardedAd
        else loadedFreezeRewardedAd ?: loadedRoomRewardedAd
        if (ad === loadedRoomRewardedAd) loadedRoomRewardedAd = null
        if (ad === loadedFreezeRewardedAd) loadedFreezeRewardedAd = null
        return ad
    }

    /** Whether the last "yes" actually played an ad (the thank-you wording depends on it). */
    private val _lastAdWasShown = MutableStateFlow(false)
    val lastAdWasShown: StateFlow<Boolean> = _lastAdWasShown.asStateFlow()

    private fun showNoAdAvailable() {
        _isAdPlaying.value = false
        _lastAdWasShown.value = false
        _showGratitudeDialog.value = true
    }

    @Suppress("unused")
    private fun playFallbackCountdown(scope: CoroutineScope) {
        _isAdPlaying.value = true
        _adCountdownSeconds.value = 30

        countdownJob?.cancel()
        countdownJob = scope.launch {
            for (sec in 30 downTo 1) {
                _adCountdownSeconds.value = sec
                delay(1000L)
            }
            _adCountdownSeconds.value = 0
            _isAdPlaying.value = false
            _showGratitudeDialog.value = true
        }
    }

    /**
     * User chose to skip or dismiss the voluntary prompt.
     */
    fun dismissPrompt() {
        _showServerSupportPrompt.value = false
    }

    /**
     * Close the fallback ad player (if user exits early or finishes).
     */
    fun closeAdPlayer() {
        countdownJob?.cancel()
        countdownJob = null
        _isAdPlaying.value = false
    }

    /**
     * Dismiss the thank you / gratitude dialog.
     */
    fun dismissGratitude() {
        _showGratitudeDialog.value = false
    }

    fun isEmulator(): Boolean {
        val fingerprint = android.os.Build.FINGERPRINT
        val model = android.os.Build.MODEL
        val manufacturer = android.os.Build.MANUFACTURER
        val brand = android.os.Build.BRAND
        val device = android.os.Build.DEVICE
        val product = android.os.Build.PRODUCT
        val hardware = android.os.Build.HARDWARE

        return fingerprint.startsWith("generic")
            || model.contains("google_sdk")
            || model.contains("Emulator")
            || model.contains("Android SDK built for")
            || manufacturer.contains("Genymotion")
            || (brand.startsWith("generic") && device.startsWith("generic"))
            || "google_sdk" == product
            || hardware.contains("goldfish")
            || hardware.contains("ranchu")
            || product.contains("sdk_google")
            || product.contains("google_sdk")
            || product.startsWith("sdk_")
            || product.contains("vbox86p")
            || product.contains("emulator")
            || product.contains("simulator")
    }

    private fun findActivity(context: Context): Activity? {
        var currentContext = context
        while (currentContext is ContextWrapper) {
            if (currentContext is Activity) return currentContext
            currentContext = currentContext.baseContext
        }
        return null
    }
}
