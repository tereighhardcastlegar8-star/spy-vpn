package com.spyvpn.android.ads

/**
 * Google AdMob configuration for Spy VPN Free (Play Store edition).
 *
 * IMPORTANT BEFORE UPLOADING TO GOOGLE PLAY:
 * Replace these official Google Test Ad Unit IDs with your real AdMob IDs
 * from https://admob.google.com (and update `admob_app_id` in res/values/strings.xml).
 */
object AdConfig {
    // Official Google AdMob Test IDs (safe for testing, never ban your account)
    const val BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"
    const val REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

    // Minimum time between interstitial ads (60 seconds) to keep UX smooth and Play-compliant
    const val INTERSTITIAL_COOLDOWN_MS = 60_000L

    // Rewarded ad unlocks Fast/VIP VPS selection for 2 hours
    const val REWARD_UNLOCK_DURATION_MS = 2 * 60 * 60 * 1000L
}
