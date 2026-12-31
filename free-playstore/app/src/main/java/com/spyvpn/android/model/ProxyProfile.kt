package com.spyvpn.android.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class ProxyProtocol(val displayName: String, val badgeColorHex: Long) {
    VLESS("VLESS", 0xFF00E5FF),
    VMESS("VMess", 0xFF7C4DFF),
    TROJAN("Trojan", 0xFFFF6D00),
    SHADOWSOCKS("Shadowsocks", 0xFF00E676),
    HYSTERIA2("Hysteria2", 0xFFFF4081),
    TUIC("TUIC", 0xFF40C4FF)
}

@Serializable
data class ProxyProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val protocol: ProxyProtocol,
    val address: String,
    val port: Int,
    val uuidOrPassword: String,
    val network: String = "tcp",
    val security: String = "none",
    val sni: String = "",
    val host: String = "",
    val path: String = "",
    val fingerprint: String = "",
    val publicKey: String = "",
    val shortId: String = "",
    val flow: String = "",
    val alpn: String = "",
    val method: String = "",
    val rawUri: String,
    val subscriptionId: String? = null,
    val latencyMs: Long? = null,
    val isFavorite: Boolean = false,
    val lastTestedAt: Long = 0L
) {
    val endpointSummary: String
        get() = "$address:$port • ${network.uppercase()}${if (security != "none" && security.isNotBlank()) " • ${security.uppercase()}" else ""}"
}
