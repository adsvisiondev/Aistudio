package com.example.data.local

import android.content.Context
import android.content.Intent
import com.example.model.AppSplitInfo
import com.example.model.RegionPresets
import com.example.model.TunnelProtocol
import com.example.network.WarpRegistrationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class WarpProfileRepository(
    private val context: Context,
    private val dao: WarpDao
) {
    val allProfiles: Flow<List<WarpProfileEntity>> = dao.observeAllProfiles()
    val activeProfile: Flow<WarpProfileEntity?> = dao.observeActiveProfile()
    val recentLogs: Flow<List<ConnectionLogEntity>> = dao.observeRecentLogs()

    suspend fun saveRegisteredWarpProfile(
        reg: WarpRegistrationResult,
        regionId: String,
        dohUrl: String
    ): Long {
        val preset = RegionPresets.findById(regionId)
        val profile = WarpProfileEntity(
            name = "WARP • ${preset.code} (${reg.accountType.uppercase()})",
            protocolId = preset.recommendedProtocol.id,
            regionId = preset.id,
            privateKey = reg.privateKey,
            publicKey = reg.publicKey,
            peerPublicKey = reg.peerPublicKey,
            endpointHost = reg.endpointHost,
            endpointPort = reg.endpointPort,
            addressV4 = reg.addressV4,
            addressV6 = reg.addressV6,
            mtu = preset.recommendedMtu,
            jc = preset.junkPacketCount,
            jmin = preset.junkMinSize,
            jmax = preset.junkMaxSize,
            s1 = 15,
            s2 = 24,
            dohUrl = dohUrl,
            warpClientId = reg.clientId,
            licenseKey = reg.licenseKey,
            isActive = true
        )
        val newId = dao.insertProfile(profile)
        dao.setActiveProfile(newId)
        return newId
    }

    suspend fun activateProfile(id: Long) {
        dao.setActiveProfile(id)
    }

    suspend fun deleteProfile(id: Long) {
        dao.deleteProfileById(id)
    }

    suspend fun logSession(
        regionId: String,
        protocolId: String,
        endpoint: String,
        durationSec: Long,
        bytesTotal: Long,
        dnsQueriesResolved: Long,
        startedAtMs: Long
    ) {
        if (durationSec <= 0L && dnsQueriesResolved <= 0L) return
        dao.insertLog(
            ConnectionLogEntity(
                regionId = regionId,
                protocolId = protocolId,
                endpoint = endpoint,
                durationSec = durationSec,
                bytesTotal = bytesTotal,
                dnsQueriesResolved = dnsQueriesResolved,
                startedAtMs = startedAtMs
            )
        )
    }

    suspend fun clearLogs() {
        dao.clearLogs()
    }

    /**
     * Parses a real WireGuard / AmneziaWG .conf string into a WarpProfileEntity and saves it.
     */
    suspend fun importWireGuardConf(rawText: String, profileName: String? = null): Result<Long> =
        runCatching {
            val map = mutableMapOf<String, String>()
            rawText.lines().forEach { rawLine ->
                val line = rawLine.substringBefore('#').trim()
                if (line.isNotEmpty() && !line.startsWith("[")) {
                    val eqIdx = line.indexOf('=')
                    if (eqIdx > 0) {
                        val k = line.substring(0, eqIdx).trim().lowercase()
                        val v = line.substring(eqIdx + 1).trim()
                        map[k] = v
                    }
                }
            }
            val privKey = map["privatekey"] ?: error("Missing PrivateKey in config")
            val peerPub = map["publickey"] ?: error("Missing Peer PublicKey in config")
            val endpointRaw = map["endpoint"] ?: "162.159.192.1:2408"
            val lastColon = endpointRaw.lastIndexOf(':')
            val host = if (lastColon > 0) endpointRaw.substring(0, lastColon).trim('[', ']') else endpointRaw
            val port = if (lastColon > 0) endpointRaw.substring(lastColon + 1).toIntOrNull() ?: 2408 else 2408

            val addrs = (map["address"] ?: "172.16.0.2/32").split(",").map { it.trim() }
            val v4 = addrs.firstOrNull { !it.contains(":") } ?: "172.16.0.2/32"
            val v6 = addrs.firstOrNull { it.contains(":") } ?: "fd01:db8:1111::2/128"
            val mtu = map["mtu"]?.toIntOrNull() ?: 1280
            val jc = map["jc"]?.toIntOrNull() ?: 0
            val jmin = map["jmin"]?.toIntOrNull() ?: 0
            val jmax = map["jmax"]?.toIntOrNull() ?: 0
            val s1 = map["s1"]?.toIntOrNull() ?: 0
            val s2 = map["s2"]?.toIntOrNull() ?: 0
            val protocol = if (jc > 0 || s1 > 0) TunnelProtocol.AMNEZIA_WG.id else TunnelProtocol.WARP_DOH.id

            val entity = WarpProfileEntity(
                name = profileName?.takeIf { it.isNotBlank() } ?: "Imported ($host)",
                protocolId = protocol,
                regionId = "global_auto",
                privateKey = privKey,
                publicKey = "",
                peerPublicKey = peerPub,
                endpointHost = host,
                endpointPort = port,
                addressV4 = v4,
                addressV6 = v6,
                mtu = mtu,
                jc = jc,
                jmin = jmin,
                jmax = jmax,
                s1 = s1,
                s2 = s2,
                dohUrl = "https://cloudflare-dns.com/dns-query",
                warpClientId = "",
                licenseKey = "",
                isActive = true
            )
            val id = dao.insertProfile(entity)
            dao.setActiveProfile(id)
            id
        }

    fun exportAsWireGuardConf(profile: WarpProfileEntity): String {
        val sb = StringBuilder()
        sb.appendLine("[Interface]")
        sb.appendLine("PrivateKey = ${profile.privateKey}")
        sb.appendLine("Address = ${profile.addressV4}, ${profile.addressV6}")
        sb.appendLine("DNS = 1.1.1.1, 1.0.0.1")
        sb.appendLine("MTU = ${profile.mtu}")
        if (profile.jc > 0) {
            sb.appendLine("Jc = ${profile.jc}")
            sb.appendLine("Jmin = ${profile.jmin}")
            sb.appendLine("Jmax = ${profile.jmax}")
            sb.appendLine("S1 = ${profile.s1}")
            sb.appendLine("S2 = ${profile.s2}")
        }
        sb.appendLine()
        sb.appendLine("[Peer]")
        sb.appendLine("PublicKey = ${profile.peerPublicKey}")
        sb.appendLine("AllowedIPs = 0.0.0.0/0, ::/0")
        sb.appendLine("Endpoint = ${profile.endpointHost}:${profile.endpointPort}")
        sb.appendLine("PersistentKeepalive = 25")
        return sb.toString()
    }

    /**
     * Queries real launchable apps via PackageManager using the least-privilege <queries> intent.
     */
    suspend fun loadLaunchableApps(bypassedPackages: Set<String>): List<AppSplitInfo> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = pm.queryIntentActivities(intent, 0)
            resolveInfos
                .mapNotNull { ri ->
                    val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName) return@mapNotNull null
                    val label = ri.loadLabel(pm)?.toString() ?: pkg
                    AppSplitInfo(
                        packageName = pkg,
                        appName = label,
                        isBypassed = pkg in bypassedPackages
                    )
                }
                .distinctBy { it.packageName }
                .sortedWith(compareByDescending<AppSplitInfo> { it.isBypassed }.thenBy { it.appName.lowercase() })
        }
}
