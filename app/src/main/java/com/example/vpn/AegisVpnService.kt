package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.model.DohProvider
import com.example.model.TunnelProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer

class AegisVpnService : VpnService() {

    companion object {
        const val ACTION_START = "com.example.vpn.ACTION_START"
        const val ACTION_STOP = "com.example.vpn.ACTION_STOP"

        const val EXTRA_DOH_URL = "extra_doh_url"
        const val EXTRA_BOOTSTRAP_IP = "extra_bootstrap_ip"
        const val EXTRA_ENDPOINT_LABEL = "extra_endpoint_label"
        const val EXTRA_PROTOCOL_ID = "extra_protocol_id"
        const val EXTRA_REGION_ID = "extra_region_id"
        const val EXTRA_MTU = "extra_mtu"
        const val EXTRA_IPV6_GUARD = "extra_ipv6_guard"
        const val EXTRA_BYPASS_PACKAGES = "extra_bypass_packages"

        private const val CHANNEL_ID = "aegis_warp_tunnel_channel"
        private const val NOTIFICATION_ID = 2408

        private const val TUN_IPV4_ADDR = "10.111.222.1"
        private const val TUN_DNS_IPV4 = "10.111.222.2"
        private const val TUN_IPV6_ADDR = "fd00:1111:2222::1"
        private const val TUN_DNS_IPV6 = "fd00:1111:2222::2"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunnelJob: Job? = null
    private var vpnInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTunnel()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                val dohUrl = intent?.getStringExtra(EXTRA_DOH_URL)
                    ?: DohProvider.CLOUDFLARE.url
                val bootstrapIp = intent?.getStringExtra(EXTRA_BOOTSTRAP_IP)
                    ?: DohProvider.CLOUDFLARE.bootstrapIp
                val endpointLabel = intent?.getStringExtra(EXTRA_ENDPOINT_LABEL)
                    ?: "cloudflare-dns.com"
                val protocolId = intent?.getStringExtra(EXTRA_PROTOCOL_ID)
                    ?: TunnelProtocol.WARP_DOH.id
                val protocol = TunnelProtocol.entries.firstOrNull { it.id == protocolId }
                    ?: TunnelProtocol.WARP_DOH
                val regionId = intent?.getStringExtra(EXTRA_REGION_ID) ?: "global_auto"
                val mtu = intent?.getIntExtra(EXTRA_MTU, 1380) ?: 1380
                val ipv6Guard = intent?.getBooleanExtra(EXTRA_IPV6_GUARD, true) ?: true
                val bypassPackages = intent?.getStringArrayListExtra(EXTRA_BYPASS_PACKAGES)
                    ?: arrayListOf()

                startTunnel(
                    dohUrl = dohUrl,
                    bootstrapIp = bootstrapIp,
                    endpointLabel = endpointLabel,
                    protocol = protocol,
                    regionId = regionId,
                    mtu = mtu,
                    ipv6Guard = ipv6Guard,
                    bypassPackages = bypassPackages
                )
                return START_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun startTunnel(
        dohUrl: String,
        bootstrapIp: String,
        endpointLabel: String,
        protocol: TunnelProtocol,
        regionId: String,
        mtu: Int,
        ipv6Guard: Boolean,
        bypassPackages: List<String>
    ) {
        tunnelJob?.cancel()
        closeInterfaceSafely()

        VpnStateHolder.setConnecting(
            endpoint = endpointLabel,
            protocol = protocol,
            regionId = regionId,
            mtu = mtu
        )

        ensureNotificationChannel()
        val connectingNotif = buildNotification(
            title = getString(R.string.vpn_notification_title_connecting),
            content = "$endpointLabel • MTU $mtu"
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                connectingNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, connectingNotif)
        }

        try {
            val builder = Builder()
                .setSession("Aegis Warp ($regionId)")
                .setMtu(mtu.coerceIn(1200, 1500))
                .addAddress(TUN_IPV4_ADDR, 30)
                .addDnsServer(TUN_DNS_IPV4)
                .addRoute(TUN_DNS_IPV4, 32)

            if (ipv6Guard) {
                builder.addAddress(TUN_IPV6_ADDR, 128)
                builder.addDnsServer(TUN_DNS_IPV6)
                builder.addRoute(TUN_DNS_IPV6, 128)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            // Always exclude self so control & DoH traffic cannot loop
            runCatching { builder.addDisallowedApplication(packageName) }
            bypassPackages.forEach { pkg ->
                if (pkg.isNotBlank() && pkg != packageName) {
                    runCatching { builder.addDisallowedApplication(pkg) }
                }
            }

            val tunFd = builder.establish()
            if (tunFd == null) {
                VpnStateHolder.setError("VPN permission was revoked or interface could not be created")
                stopTunnel()
                return
            }

            vpnInterface = tunFd
            VpnStateHolder.setConnected(
                endpoint = endpointLabel,
                protocol = protocol,
                regionId = regionId,
                mtu = mtu
            )

            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(
                NOTIFICATION_ID,
                buildNotification(
                    title = getString(R.string.vpn_notification_title_connected),
                    content = "${protocol.badge} • $endpointLabel (MTU $mtu)"
                )
            )

            val packetEngine = DohPacketEngine(
                vpnService = this,
                dohUrl = dohUrl,
                bootstrapIp = bootstrapIp
            )

            tunnelJob = serviceScope.launch {
                val inputStream = FileInputStream(tunFd.fileDescriptor)
                val outputStream = FileOutputStream(tunFd.fileDescriptor)
                val writeLock = Any()
                val readBuffer = ByteBuffer.allocate(32767)

                while (isActive) {
                    val bytesRead = try {
                        inputStream.read(readBuffer.array())
                    } catch (_: Exception) {
                        break
                    }
                    if (bytesRead <= 0) {
                        if (bytesRead < 0) break
                        continue
                    }

                    val packetCopy = readBuffer.array().copyOf(bytesRead)
                    launch {
                        val responsePacket = packetEngine.processIpv4Packet(packetCopy, bytesRead)
                        if (responsePacket != null) {
                            synchronized(writeLock) {
                                runCatching {
                                    outputStream.write(responsePacket)
                                }
                            }
                            VpnStateHolder.recordDnsResolved(
                                bytesOutDelta = bytesRead,
                                bytesInDelta = responsePacket.size
                            )
                        } else {
                            VpnStateHolder.recordDnsFailed(bytesOutDelta = bytesRead)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            VpnStateHolder.setError(e.localizedMessage ?: "Tunnel initialization error")
            stopTunnel()
        }
    }

    private fun stopTunnel() {
        tunnelJob?.cancel()
        tunnelJob = null
        closeInterfaceSafely()
        VpnStateHolder.setDisconnected()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun closeInterfaceSafely() {
        runCatching { vpnInterface?.close() }
        vpnInterface = null
    }

    override fun onRevoke() {
        stopTunnel()
        super.onRevoke()
    }

    override fun onDestroy() {
        tunnelJob?.cancel()
        closeInterfaceSafely()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.vpn_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.vpn_notification_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, content: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val disconnectIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, AegisVpnService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield_notif)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.vpn_notification_action_disconnect),
                disconnectIntent
            )
            .build()
    }
}
