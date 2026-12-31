package com.spyvpn.android.network

import com.spyvpn.android.model.ProxyProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

object LatencyTester {

    suspend fun pingTcp(host: String, port: Int, timeoutMs: Int = 3000): Long? =
        withContext(Dispatchers.IO) {
            runCatching {
                val start = System.nanoTime()
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), timeoutMs)
                }
                ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            }.getOrNull()
        }

    suspend fun pingAll(
        profiles: List<ProxyProfile>,
        concurrency: Int = 8,
        onProgress: (profileId: String, latencyMs: Long?) -> Unit
    ) = coroutineScope {
        val semaphore = Semaphore(concurrency)
        profiles.map { profile ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val latency = pingTcp(profile.address, profile.port)
                    onProgress(profile.id, latency)
                }
            }
        }.awaitAll()
    }
}
