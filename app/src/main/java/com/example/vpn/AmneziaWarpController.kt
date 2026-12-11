package com.example.vpn

import android.content.Context
import com.example.data.local.WarpProfileEntity
import com.example.model.RegionPreset
import com.example.model.TunnelProtocol
import com.example.model.TunnelState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.amnezia.awg.backend.GoBackend
import org.amnezia.awg.backend.NoopTunnelActionHandler
import org.amnezia.awg.backend.Tunnel
import org.amnezia.awg.config.Config
import java.io.BufferedReader
import java.io.StringReader

/**
 * Full-device AmneziaWG / WireGuard / Cloudflare WARP userspace tunnel controller
 * powered by libam-go.so (via com.zaneschepke:amneziawg-android).
 */
class AmneziaWarpController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val goBackend: GoBackend by lazy {
        GoBackend(context.applicationContext, NoopTunnelActionHandler())
    }

    private var statsJob: Job? = null

    private val tunnel = object : Tunnel {
        override fun getName(): String = "aegis_warp"

        override fun onStateChange(newState: Tunnel.State) {
            if (newState == Tunnel.State.DOWN) {
                statsJob?.cancel()
                if (VpnStateHolder.telemetry.value.state == TunnelState.CONNECTED) {
                    VpnStateHolder.setDisconnected()
                }
            }
        }

        override fun isIpv4ResolutionPreferred(): Boolean = true

        override fun isMetered(): Boolean = false
    }

    suspend fun startFullTunnel(
        profile: WarpProfileEntity,
        region: RegionPreset,
        protocol: TunnelProtocol,
        dnsBootstrapIp: String,
        mtu: Int,
        ipv6Guard: Boolean,
        bypassedPackages: Set<String>,
        endpointHostOverride: String?,
        onFailoverNeeded: suspend () -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            statsJob?.cancel()
            val targetHost = endpointHostOverride?.takeIf { it.isNotBlank() } ?: profile.endpointHost
            val targetPort = if (endpointHostOverride.isNullOrBlank()) profile.endpointPort else region.defaultPort

            VpnStateHolder.setConnecting(
                endpoint = "$targetHost:$targetPort",
                protocol = protocol,
                regionId = region.id,
                mtu = mtu
            )

            val confText = buildConfigString(
                profile = profile,
                region = region,
                protocol = protocol,
                dnsIp = dnsBootstrapIp,
                mtu = mtu,
                ipv6Guard = ipv6Guard,
                bypassedPackages = bypassedPackages,
                endpointHost = targetHost,
                endpointPort = targetPort
            )

            val parsedConfig = Config.parse(BufferedReader(StringReader(confText)))
            goBackend.setState(tunnel, Tunnel.State.UP, parsedConfig)

            VpnStateHolder.setConnected(
                endpoint = "$targetHost:$targetPort",
                protocol = protocol,
                regionId = region.id,
                mtu = mtu,
                isFullTunnel = true
            )

            startStatsAndWatchdog(onFailoverNeeded)
        }.onFailure { err ->
            VpnStateHolder.setError(err.localizedMessage ?: "Full tunnel start failed")
        }
    }

    suspend fun stopFullTunnel() = withContext(Dispatchers.IO) {
        statsJob?.cancel()
        statsJob = null
        runCatching {
            goBackend.setState(tunnel, Tunnel.State.DOWN, null)
        }
        VpnStateHolder.setDisconnected()
    }

    private fun startStatsAndWatchdog(onFailoverNeeded: suspend () -> Unit) {
        statsJob?.cancel()
        statsJob = scope.launch {
            var zeroRxTicks = 0
            var failoverTriggered = false
            while (isActive) {
                delay(1000L)
                val stats = runCatching { goBackend.getStatistics(tunnel) }.getOrNull()
                if (stats != null) {
                    val rx = stats.totalRx()
                    val tx = stats.totalTx()
                    VpnStateHolder.updateFullTunnelStats(bytesIn = rx, bytesOut = tx)
                    if (rx == 0L && tx > 0L) {
                        zeroRxTicks++
                        if (zeroRxTicks >= 8 && !failoverTriggered) {
                            failoverTriggered = true
                            onFailoverNeeded()
                        }
                    } else if (rx > 0L) {
                        zeroRxTicks = 0
                    }
                }
            }
        }
    }

    fun buildConfigString(
        profile: WarpProfileEntity,
        region: RegionPreset,
        protocol: TunnelProtocol,
        dnsIp: String,
        mtu: Int,
        ipv6Guard: Boolean,
        bypassedPackages: Set<String>,
        endpointHost: String,
        endpointPort: Int
    ): String {
        val sb = StringBuilder()
        sb.appendLine("[Interface]")
        sb.appendLine("PrivateKey = ${profile.privateKey}")
        val addresses = if (ipv6Guard && profile.addressV6.isNotBlank()) {
            "${profile.addressV4}, ${profile.addressV6}"
        } else {
            profile.addressV4
        }
        sb.appendLine("Address = $addresses")
        sb.appendLine("DNS = $dnsIp")
        sb.appendLine("MTU = ${mtu.coerceIn(1200, 1500)}")

        val excluded = (bypassedPackages + context.packageName)
            .filter { it.isNotBlank() }
            .distinct()
        if (excluded.isNotEmpty()) {
            sb.appendLine("ExcludedApplications = ${excluded.joinToString(", ")}")
        }

        // Apply AmneziaWG junk-packet obfuscation.
        // Note: For Cloudflare WARP peers (s1 == 0 && s2 == 0), keep standard WireGuard headers (H1..H4 = 1..4)
        // while injecting DPI-defeating Jc/Jmin/Jmax junk packets so WARP servers accept the handshake.
        val useJunk = protocol == TunnelProtocol.AMNEZIA_WG ||
            protocol == TunnelProtocol.MASQUE_TLS_FRAG ||
            profile.jc > 0 ||
            region.junkPacketCount > 0

        if (useJunk) {
            val jc = if (profile.jc > 0) profile.jc else region.junkPacketCount
            val jmin = if (profile.jmin > 0) profile.jmin else region.junkMinSize
            val jmax = if (profile.jmax > 0) profile.jmax else region.junkMaxSize
            sb.appendLine("Jc = $jc")
            sb.appendLine("Jmin = $jmin")
            sb.appendLine("Jmax = $jmax")
            if (profile.warpClientId.isBlank() && (profile.s1 > 0 || profile.s2 > 0)) {
                sb.appendLine("S1 = ${profile.s1}")
                sb.appendLine("S2 = ${profile.s2}")
            } else {
                sb.appendLine("S1 = 0")
                sb.appendLine("S2 = 0")
                sb.appendLine("H1 = 1")
                sb.appendLine("H2 = 2")
                sb.appendLine("H3 = 3")
                sb.appendLine("H4 = 4")
            }
        }

        sb.appendLine()
        sb.appendLine("[Peer]")
        sb.appendLine("PublicKey = ${profile.peerPublicKey}")
        val allowedIps = if (ipv6Guard) "0.0.0.0/0, ::/0" else "0.0.0.0/0"
        sb.appendLine("AllowedIPs = $allowedIps")
        sb.appendLine("Endpoint = $endpointHost:$endpointPort")
        sb.appendLine("PersistentKeepalive = 25")
        return sb.toString()
    }
}
