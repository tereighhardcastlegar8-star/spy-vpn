package com.spyvpn.android.service

import com.spyvpn.android.model.ConnectionState
import com.spyvpn.android.model.TrafficStats
import com.spyvpn.android.model.VpnRuntimeStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object VpnStateHolder {
    private val _status = MutableStateFlow(VpnRuntimeStatus())
    val status: StateFlow<VpnRuntimeStatus> = _status.asStateFlow()

    fun updateState(
        state: ConnectionState,
        profileId: String? = _status.value.activeProfileId,
        profileName: String? = _status.value.activeProfileName,
        endpoint: String? = _status.value.activeEndpoint,
        error: String? = null
    ) {
        _status.update { current ->
            current.copy(
                state = state,
                activeProfileId = profileId,
                activeProfileName = profileName,
                activeEndpoint = endpoint,
                lastError = error,
                traffic = if (state == ConnectionState.DISCONNECTED) {
                    TrafficStats()
                } else if (state == ConnectionState.CONNECTED && current.traffic.connectedSinceMs == 0L) {
                    current.traffic.copy(connectedSinceMs = System.currentTimeMillis())
                } else {
                    current.traffic
                }
            )
        }
    }

    fun updateTraffic(rxSpeed: Long, txSpeed: Long, totalRx: Long, totalTx: Long) {
        _status.update { current ->
            current.copy(
                traffic = current.traffic.copy(
                    rxSpeedBytesPerSec = rxSpeed,
                    txSpeedBytesPerSec = txSpeed,
                    totalRxBytes = totalRx,
                    totalTxBytes = totalTx
                )
            )
        }
    }

    fun incrementReconnectCount() {
        _status.update { current ->
            current.copy(
                traffic = current.traffic.copy(reconnectCount = current.traffic.reconnectCount + 1)
            )
        }
    }

    fun updateNetworkType(type: String) {
        _status.update { it.copy(networkType = type) }
    }
}
