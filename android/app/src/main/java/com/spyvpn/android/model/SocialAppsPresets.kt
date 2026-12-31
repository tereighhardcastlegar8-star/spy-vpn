package com.spyvpn.android.model

object SocialAppsPresets {
    /**
     * Android package names for WhatsApp, YouTube, Facebook, Instagram, and Telegram
     * (including common official variants such as WhatsApp Business, Facebook Lite, Telegram X).
     */
    val androidPackages: List<String> = listOf(
        // WhatsApp
        "com.whatsapp",
        "com.whatsapp.w4b",
        // YouTube
        "com.google.android.youtube",
        "com.google.android.apps.youtube.music",
        // Facebook
        "com.facebook.katana",
        "com.facebook.lite",
        "com.facebook.orca",
        // Instagram
        "com.instagram.android",
        "com.instagram.lite",
        // Telegram
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.thunderdog.challegram",
        // Browsers & Google (so Antigravity & web links route via Xray rules)
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.google.android.googlequicksearchbox"
    )

    /**
     * Domains & IP/domain rules for WhatsApp, YouTube, Facebook, Instagram, Telegram, and Google/Antigravity.
     */
    val domains: List<String> = listOf(
        // WhatsApp
        "domain:whatsapp.com",
        "domain:whatsapp.net",
        "domain:wa.me",
        // YouTube
        "domain:youtube.com",
        "domain:youtu.be",
        "domain:googlevideo.com",
        "domain:ytimg.com",
        "domain:youtubei.googleapis.com",
        // Facebook
        "domain:facebook.com",
        "domain:fb.com",
        "domain:fbcdn.net",
        "domain:fbsbx.com",
        "domain:messenger.com",
        // Instagram
        "domain:instagram.com",
        "domain:cdninstagram.com",
        // Telegram
        "domain:telegram.org",
        "domain:telegram.me",
        "domain:t.me",
        "domain:telegra.ph",
        "domain:tdesktop.com",
        "domain:telesco.pe",
        // Google & Antigravity AI
        "domain:antigravity.google",
        "domain:gemini.google.com",
        "domain:aistudio.google.com",
        "domain:ai.google.dev",
        "domain:generativelanguage.googleapis.com",
        "domain:alkalimakersuite-pa.clients6.google.com",
        "domain:googleapis.com",
        "domain:gstatic.com",
        "domain:googleusercontent.com",
        "domain:accounts.google.com",
        "domain:google.com"
    )

    /**
     * Telegram official data-center CIDR ranges so MTProto/TCP traffic works even by raw IP.
     */
    val telegramCidrs: List<String> = listOf(
        "91.108.4.0/22",
        "91.108.8.0/22",
        "91.108.12.0/22",
        "91.108.16.0/22",
        "91.108.20.0/22",
        "91.108.56.0/22",
        "149.154.160.0/20",
        "185.76.151.0/24"
    )

    val adDomains: List<String> = listOf(
        "domain:doubleclick.net",
        "domain:googlesyndication.com",
        "domain:googleadservices.com",
        "domain:adservice.google.com",
        "domain:pagead2.googlesyndication.com",
        "domain:ads.facebook.com",
        "domain:an.facebook.com",
        "domain:ads.youtube.com",
        "domain:ads.tiktok.com",
        "domain:analytics.tiktok.com",
        "domain:app-measurement.com",
        "domain:adnxs.com",
        "domain:adsrvr.org",
        "domain:taboola.com",
        "domain:outbrain.com",
        "domain:criteo.com",
        "domain:pubmatic.com",
        "domain:rubiconproject.com",
        "domain:applovin.com",
        "domain:unityads.unity3d.com",
        "domain:vungle.com",
        "domain:inmobi.com",
        "domain:yandexadexchange.net",
        "domain:an.yandex.ru",
        "domain:mc.yandex.ru"
    )
}
