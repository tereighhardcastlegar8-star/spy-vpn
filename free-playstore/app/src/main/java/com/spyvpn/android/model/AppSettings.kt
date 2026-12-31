package com.spyvpn.android.model

import kotlinx.serialization.Serializable

@Serializable
enum class RoutingMode {
    GLOBAL,
    BYPASS_LAN,
    SOCIAL_ONLY,
    CUSTOM
}

@Serializable
enum class SplitTunnelMode {
    DISABLED,
    BYPASS_SELECTED,
    ONLY_SELECTED
}

@Serializable
enum class AppLanguage {
    SYSTEM,
    ARABIC,
    RUSSIAN,
    ENGLISH
}

@Serializable
data class AppSettings(
    val routingMode: RoutingMode = RoutingMode.SOCIAL_ONLY,
    val splitTunnelMode: SplitTunnelMode = SplitTunnelMode.DISABLED,
    val splitTunnelPackages: Set<String> = emptySet(),
    val primaryDns: String = "94.140.14.14",
    val secondaryDns: String = "1.1.1.1",
    val dnsLeakProtection: Boolean = true,
    val blockAds: Boolean = true,
    val autoReconnectWatchdog: Boolean = true,
    val watchdogIntervalSec: Int = 15,
    val reconnectOnNetworkSwitch: Boolean = true,
    val autoConnectOnBoot: Boolean = false,
    val smartAutoSwitch: Boolean = true,
    val tcpKeepAliveSec: Int = 15,
    val mtu: Int = 1420,
    val ipv6Enabled: Boolean = false,
    val muxEnabled: Boolean = true,
    val language: AppLanguage = AppLanguage.SYSTEM
)
