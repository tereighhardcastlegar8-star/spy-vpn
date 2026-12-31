package com.spyvpn.android.network

import com.spyvpn.android.model.ProxyProfile
import com.spyvpn.android.model.Subscription
import com.spyvpn.android.parser.ProxyUriParser
import com.spyvpn.android.util.SpyLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class SubscriptionFetchResult(
    val subscription: Subscription,
    val profiles: List<ProxyProfile>
)

object SubscriptionFetcher {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun fetch(existing: Subscription): Result<SubscriptionFetchResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                SpyLogger.i("SubFetcher", "Fetching subscription: ${existing.name}")
                val request = Request.Builder()
                    .url(existing.url.trim())
                    .header("User-Agent", "SpyVPN/1.0 (HappCompatible; Android)")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code}: ${response.message}")
                    }
                    val body = response.body?.string().orEmpty()
                    val userInfo = ProxyUriParser.parseUserInfoHeader(
                        response.header("Subscription-Userinfo")
                    )
                    val profileTitle = response.header("Profile-Title")?.let { raw ->
                        if (raw.startsWith("base64:", ignoreCase = true)) {
                            runCatching {
                                String(
                                    java.util.Base64.getDecoder().decode(raw.substringAfter(":")),
                                    Charsets.UTF_8
                                )
                            }.getOrNull()
                        } else raw
                    }

                    val profiles = ProxyUriParser.parseSubscriptionPayload(body, existing.id)
                    if (profiles.isEmpty()) {
                        error("No valid proxy nodes found in subscription response")
                    }

                    val updatedSub = existing.copy(
                        name = if (existing.name.isBlank() && !profileTitle.isNullOrBlank()) profileTitle else existing.name,
                        lastUpdatedAt = System.currentTimeMillis(),
                        uploadBytes = userInfo.uploadBytes,
                        downloadBytes = userInfo.downloadBytes,
                        totalBytes = userInfo.totalBytes,
                        expireTimestampSec = userInfo.expireTimestampSec,
                        profileCount = profiles.size
                    )

                    SpyLogger.i("SubFetcher", "Loaded ${profiles.size} nodes for ${updatedSub.name}")
                    SubscriptionFetchResult(updatedSub, profiles)
                }
            }.onFailure { err ->
                SpyLogger.e("SubFetcher", "Failed to fetch ${existing.name}: ${err.message}")
            }
        }
}
