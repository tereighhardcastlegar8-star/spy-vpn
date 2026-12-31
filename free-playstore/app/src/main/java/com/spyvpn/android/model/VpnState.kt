package com.spyvpn.android.model

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DISCONNECTING
}

data class TrafficStats(
    val rxSpeedBytesPerSec: Long = 0L,
    val txSpeedBytesPerSec: Long = 0L,
    val totalRxBytes: Long = 0L,
    val totalTxBytes: Long = 0L,
    val connectedSinceMs: Long = 0L,
    val reconnectCount: Int = 0
)

data class VpnRuntimeStatus(
    val state: ConnectionState = ConnectionState.DISCONNECTED,
    val activeProfileId: String? = null,
    val activeProfileName: String? = null,
    val activeEndpoint: String? = null,
    val traffic: TrafficStats = TrafficStats(),
    val lastError: String? = null,
    val networkType: String = "Unknown"
)
