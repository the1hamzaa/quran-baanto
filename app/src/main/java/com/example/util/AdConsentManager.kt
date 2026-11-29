package com.example.util

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Google's consent flow (User Messaging Platform), required by AdMob for users in the EEA, UK and
 * Switzerland. Ads are only initialised and loaded once consent has been gathered (or isn't
 * needed where the user lives). The consent message itself is configured in the AdMob console
 * under Privacy & messaging; outside those regions nothing is shown.
 */
object AdConsentManager {

    private val adsInitialized = AtomicBoolean(false)

    private val _privacyOptionsRequired = MutableStateFlow(false)
    /** True when the user must be offered a way to change their ad consent (shown in Settings). */
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private fun consentInfo(context: Context): ConsentInformation =
        UserMessagingPlatform.getConsentInformation(context)

    /** Call once from the launcher Activity. Shows the consent form if (and only if) it's required. */
    fun gatherConsent(activity: Activity) {
        if (ServerSupportAdManager.isEmulator()) return
        val info = consentInfo(activity)
        info.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { _ ->
                    _privacyOptionsRequired.value =
                        info.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                    initializeAdsIfAllowed(activity.applicationContext)
                }
            },
            { _ ->
                // Couldn't reach the consent service: fall back to the last known answer.
                initializeAdsIfAllowed(activity.applicationContext)
            }
        )
        // Consent from a previous session can be used straight away.
        initializeAdsIfAllowed(activity.applicationContext)
    }

    /** Opens the consent form again so the user can change their choice (Settings button). */
    fun showPrivacyOptions(activity: Activity, onDone: () -> Unit = {}) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { _ -> onDone() }
    }

    private fun initializeAdsIfAllowed(appContext: Context) {
        if (!consentInfo(appContext).canRequestAds()) return
        if (!adsInitialized.compareAndSet(false, true)) return
        Thread {
            try {
                MobileAds.initialize(appContext) { ServerSupportAdManager.preloadAd(appContext) }
            } catch (_: Throwable) {
                adsInitialized.set(false)
            }
        }.start()
    }
}
