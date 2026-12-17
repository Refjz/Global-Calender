package app.kalenderglobal.ads

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import app.kalenderglobal.BuildConfig
import app.kalenderglobal.billing.Premium
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AdMob: one banner under the calendar, and interstitials at navigation
 * points (leaving Settings/Shift/Long weekend, every 5th month change), at
 * most once a minute and never in the first 30 s, on launch, or while
 * an event is being edited. Consent (GDPR/EEA) is asked through Google's UMP
 * before any ad request. Debug builds use Google's test ad units.
 * Nothing is shown once the user bought "remove ads" ([Premium]).
 */
object Ads {
    private const val BANNER_ID = "ca-app-pub-3600682937462293/3266469654"
    private const val INTERSTITIAL_ID = "ca-app-pub-3600682937462293/1983956387"
    private const val TEST_BANNER_ID = "ca-app-pub-3940256099942544/9214589741"
    private const val TEST_INTERSTITIAL_ID = "ca-app-pub-3940256099942544/1033173712"

    /** Full-screen ads on/off. */
    const val INTERSTITIAL_ENABLED = true
    private const val INTERSTITIAL_MIN_GAP_MS = 60 * 1000L
    private const val NO_INTERSTITIAL_FIRST_MS = 30 * 1000L
    /** Show one on every Nth month change in the calendar. */
    private const val MONTH_CHANGES_PER_AD = 5
    private var monthChanges = 0

    private val bannerId get() = if (BuildConfig.DEBUG) TEST_BANNER_ID else BANNER_ID
    private val interstitialId get() = if (BuildConfig.DEBUG) TEST_INTERSTITIAL_ID else INTERSTITIAL_ID

    private val started = AtomicBoolean(false)
    var canShow by mutableStateOf(false)
        private set

    private var interstitial: InterstitialAd? = null
    private var lastInterstitialAt = 0L
    private val sessionStart = SystemClock.elapsedRealtime()

    /** Call from the activity: asks for consent where the law requires it, then starts the SDK. */
    fun init(activity: Activity) {
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    if (consent.canRequestAds()) start(activity)
                }
            },
            { if (consent.canRequestAds()) start(activity) },
        )
        if (consent.canRequestAds()) start(activity)
    }

    private fun start(context: Context) {
        if (!started.compareAndSet(false, true)) return
        MobileAds.initialize(context.applicationContext) {
            canShow = true
            loadInterstitial(context.applicationContext)
        }
    }

    private fun loadInterstitial(context: Context) {
        if (!INTERSTITIAL_ENABLED || interstitial != null || Premium.active) return
        InterstitialAd.load(
            context, interstitialId, AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad }
                override fun onAdFailedToLoad(error: LoadAdError) { interstitial = null }
            },
        )
    }

    /** At a natural pause; shows only if loaded and the frequency cap allows. */
    fun maybeShowInterstitial(activity: Activity) {
        if (!INTERSTITIAL_ENABLED || !canShow || Premium.active) return
        val now = SystemClock.elapsedRealtime()
        if (now - sessionStart < NO_INTERSTITIAL_FIRST_MS) return
        if (lastInterstitialAt != 0L && now - lastInterstitialAt < INTERSTITIAL_MIN_GAP_MS) return
        val ad = interstitial ?: run { loadInterstitial(activity.applicationContext); return }
        interstitial = null
        lastInterstitialAt = now
        ad.show(activity)
        loadInterstitial(activity.applicationContext)
    }

    /** Counts month navigation; every few changes is a chance for an interstitial. */
    fun onMonthChanged(activity: Activity) {
        monthChanges++
        if (monthChanges % MONTH_CHANGES_PER_AD == 0) maybeShowInterstitial(activity)
    }

    /** Lets the user reopen the consent form (required for EEA users). */
    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { }
    }

    fun privacyOptionsRequired(context: Context): Boolean =
        UserMessagingPlatform.getConsentInformation(context).privacyOptionsRequirementStatus ==
            com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    @Composable
    fun Banner(modifier: Modifier = Modifier) {
        if (!canShow || Premium.active) return
        val widthDp = LocalConfiguration.current.screenWidthDp
        AndroidView(
            modifier = modifier.fillMaxWidth(),
            factory = { ctx ->
                AdView(ctx).apply {
                    setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(ctx, widthDp))
                    adUnitId = bannerId
                    loadAd(AdRequest.Builder().build())
                }
            },
            onRelease = { it.destroy() },
        )
    }
}
