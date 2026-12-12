package com.dodgerush.game

import android.app.Activity
import android.view.ViewGroup
import android.widget.FrameLayout
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

/**
 * Debug builds (what you install while testing) use Google's TEST ads, which are safe to click.
 * Release builds (what you publish on Google Play) use your real AdMob ad units.
 * NEVER click your own live ads: that can get your AdMob account banned.
 */
object AdIds {
    private val debug = BuildConfig.DEBUG

    val BANNER = if (debug) "ca-app-pub-3940256099942544/6300978111"
    else "ca-app-pub-2344532731662276/6693728719"

    val INTERSTITIAL = if (debug) "ca-app-pub-3940256099942544/1033173712"
    else "ca-app-pub-2344532731662276/1441402030"

    val REWARDED = if (debug) "ca-app-pub-3940256099942544/5224354917"
    else "ca-app-pub-2344532731662276/2915807791"
}

class AdManager(private val activity: Activity) {

    private var banner: AdView? = null
    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null
    private var gameOvers = 0

    val rewardedReady: Boolean get() = rewarded != null

    fun init(bannerContainer: FrameLayout) {
        MobileAds.initialize(activity) {}
        loadBanner(bannerContainer)
        loadInterstitial()
        loadRewarded()
    }

    private fun loadBanner(container: FrameLayout) {
        val view = AdView(activity).apply {
            setAdSize(AdSize.BANNER)
            adUnitId = AdIds.BANNER
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.CENTER_HORIZONTAL
            )
        }
        container.addView(view)
        view.loadAd(AdRequest.Builder().build())
        banner = view
    }

    private fun loadInterstitial() {
        InterstitialAd.load(
            activity, AdIds.INTERSTITIAL, AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitial = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitial = null
                }
            })
    }

    private fun loadRewarded() {
        RewardedAd.load(
            activity, AdIds.REWARDED, AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewarded = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewarded = null
                }
            })
    }

    /**
     * Call on every game over. Shows a full-screen ad every 3rd game over
     * (not every time: too many ads make players uninstall).
     */
    fun maybeShowInterstitial(onDone: () -> Unit) {
        gameOvers++
        val ad = interstitial
        if (gameOvers % 3 != 0 || ad == null) {
            onDone()
            return
        }
        interstitial = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                loadInterstitial()
                onDone()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                loadInterstitial()
                onDone()
            }
        }
        ad.show(activity)
    }

    /** Player opts in to watch an ad for a reward (continue playing). */
    fun showRewarded(onReward: () -> Unit) {
        val ad = rewarded ?: return
        rewarded = null
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                loadRewarded()
                if (earned) onReward()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                loadRewarded()
            }
        }
        ad.show(activity) { earned = true }
    }

    fun pause() = banner?.pause()
    fun resume() = banner?.resume()
    fun destroy() = banner?.destroy()
}
