package com.spyvpn.android.ads

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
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
import com.spyvpn.android.util.SpyLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AdMobManager {
    private const val TAG = "AdMobManager"

    @Volatile
    private var initialized = false
    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var lastInterstitialShownAt = 0L

    private val _fastServerUnlockedUntil = MutableStateFlow(0L)
    val fastServerUnlockedUntil: StateFlow<Long> = _fastServerUnlockedUntil.asStateFlow()

    fun isFastServerUnlocked(): Boolean = System.currentTimeMillis() < _fastServerUnlockedUntil.value

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        runCatching {
            MobileAds.initialize(context.applicationContext) {
                SpyLogger.i(TAG, "AdMob SDK initialized")
                loadInterstitial(context.applicationContext)
                loadRewarded(context.applicationContext)
            }
        }.onFailure {
            SpyLogger.w(TAG, "AdMob init warning: ${it.message}")
        }
    }

    fun loadInterstitial(context: Context) {
        val request = AdRequest.Builder().build()
        InterstitialAd.load(
            context,
            AdConfig.INTERSTITIAL_AD_UNIT_ID,
            request,
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    SpyLogger.i(TAG, "Interstitial ad loaded")
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                    SpyLogger.w(TAG, "Interstitial load failed: ${error.message}")
                }
            }
        )
    }

    fun loadRewarded(context: Context) {
        val request = AdRequest.Builder().build()
        RewardedAd.load(
            context,
            AdConfig.REWARDED_AD_UNIT_ID,
            request,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    SpyLogger.i(TAG, "Rewarded ad loaded")
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedAd = null
                    SpyLogger.w(TAG, "Rewarded load failed: ${error.message}")
                }
            }
        )
    }

    fun showInterstitialIfReady(activity: Activity, onContinue: () -> Unit) {
        val now = System.currentTimeMillis()
        val ad = interstitialAd
        if (ad == null || now - lastInterstitialShownAt < AdConfig.INTERSTITIAL_COOLDOWN_MS) {
            if (ad == null) loadInterstitial(activity.applicationContext)
            onContinue()
            return
        }

        interstitialAd = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                lastInterstitialShownAt = System.currentTimeMillis()
                loadInterstitial(activity.applicationContext)
                onContinue()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                loadInterstitial(activity.applicationContext)
                onContinue()
            }
        }
        ad.show(activity)
    }

    fun showRewardedAd(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onNotReady: () -> Unit = {}
    ) {
        val ad = rewardedAd
        if (ad == null) {
            loadRewarded(activity.applicationContext)
            onNotReady()
            return
        }

        rewardedAd = null
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                loadRewarded(activity.applicationContext)
                if (earned) {
                    onRewardEarned()
                }
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                loadRewarded(activity.applicationContext)
                onNotReady()
            }
        }

        ad.show(activity) {
            earned = true
            _fastServerUnlockedUntil.value =
                System.currentTimeMillis() + AdConfig.REWARD_UNLOCK_DURATION_MS
            SpyLogger.i(TAG, "User earned Fast VPS unlock reward (2h)")
        }
    }
}

@Composable
fun AdMobBanner(modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight(),
        factory = { ctx ->
            AdView(ctx).apply {
                setAdSize(AdSize.BANNER)
                adUnitId = AdConfig.BANNER_AD_UNIT_ID
                loadAd(AdRequest.Builder().build())
            }
        }
    )
}
