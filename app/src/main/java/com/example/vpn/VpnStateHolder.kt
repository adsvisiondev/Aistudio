package com.example.vpn

import com.example.model.TunnelProtocol
import com.example.model.TunnelState
import com.example.model.VpnTelemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object VpnStateHolder {
    private val _telemetry = MutableStateFlow(VpnTelemetry())
    val telemetry: StateFlow<VpnTelemetry> = _telemetry.asStateFlow()

    fun setConnecting(
        endpoint: String,
        protocol: TunnelProtocol,
        regionId: String,
        mtu: Int,
        isFullTunnel: Boolean = true
    ) {
        _telemetry.update {
            it.copy(
                state = TunnelState.CONNECTING,
                activeEndpoint = endpoint,
                activeProtocol = protocol,
                activeRegionId = regionId,
                activeMtu = mtu,
                isFullTunnel = isFullTunnel,
                errorMessage = null
            )
        }
    }

    fun setConnected(
        endpoint: String,
        protocol: TunnelProtocol,
        regionId: String,
        mtu: Int,
        isFullTunnel: Boolean = false
    ) {
        _telemetry.value = VpnTelemetry(
            state = TunnelState.CONNECTED,
            connectedSinceMs = System.currentTimeMillis(),
            bytesIn = 0L,
            bytesOut = 0L,
            dnsQueriesResolved = 0L,
            dnsQueriesFailed = 0L,
            activeEndpoint = endpoint,
            activeProtocol = protocol,
            activeRegionId = regionId,
            activeMtu = mtu,
            isFullTunnel = isFullTunnel,
            isFailoverRunning = false,
            errorMessage = null
        )
    }

    fun setDisconnected() {
        _telemetry.update {
            it.copy(
                state = TunnelState.DISCONNECTED,
                connectedSinceMs = 0L,
                isFailoverRunning = false,
                errorMessage = null
            )
        }
    }

    fun setError(message: String) {
        _telemetry.update {
            it.copy(
                state = TunnelState.ERROR,
                connectedSinceMs = 0L,
                isFailoverRunning = false,
                errorMessage = message
            )
        }
    }

    fun setFailoverRunning(running: Boolean) {
        _telemetry.update { it.copy(isFailoverRunning = running) }
    }

    fun updateFullTunnelStats(bytesIn: Long, bytesOut: Long) {
        _telemetry.update {
            it.copy(bytesIn = bytesIn, bytesOut = bytesOut)
        }
    }

    fun recordDnsResolved(bytesOutDelta: Int, bytesInDelta: Int) {
        _telemetry.update {
            it.copy(
                bytesOut = it.bytesOut + bytesOutDelta,
                bytesIn = it.bytesIn + bytesInDelta,
                dnsQueriesResolved = it.dnsQueriesResolved + 1
            )
        }
    }

    fun recordDnsFailed(bytesOutDelta: Int) {
        _telemetry.update {
            it.copy(
                bytesOut = it.bytesOut + bytesOutDelta,
                dnsQueriesFailed = it.dnsQueriesFailed + 1
            )
        }
    }
}
