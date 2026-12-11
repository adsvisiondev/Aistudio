package com.example.vpn

import android.net.VpnService
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

/**
 * Real IPv4 + UDP + DNS-over-HTTPS (RFC 8484) packet engine.
 * Parses incoming IPv4/UDP DNS queries from the Android TUN interface,
 * resolves them securely via HTTPS over protected sockets (preventing VPN routing loops),
 * and writes checksum-verified IPv4/UDP DNS response packets back to the TUN interface.
 */
class DohPacketEngine(
    private val vpnService: VpnService,
    private val dohUrl: String,
    private val bootstrapIp: String
) {
    private data class CachedDnsEntry(
        val responseWire: ByteArray,
        val expiresAtMs: Long
    )

    private val dnsCache = ConcurrentHashMap<String, CachedDnsEntry>()

    private val protectedSocketFactory = object : SocketFactory() {
        private val delegate = getDefault()

        override fun createSocket(): Socket {
            val s = delegate.createSocket()
            vpnService.protect(s)
            return s
        }

        override fun createSocket(host: String?, port: Int): Socket {
            val s = delegate.createSocket(host, port)
            vpnService.protect(s)
            return s
        }

        override fun createSocket(
            host: String?,
            port: Int,
            localHost: InetAddress?,
            localPort: Int
        ): Socket {
            val s = delegate.createSocket(host, port, localHost, localPort)
            vpnService.protect(s)
            return s
        }

        override fun createSocket(host: InetAddress?, port: Int): Socket {
            val s = delegate.createSocket(host, port)
            vpnService.protect(s)
            return s
        }

        override fun createSocket(
            address: InetAddress?,
            port: Int,
            localAddress: InetAddress?,
            localPort: Int
        ): Socket {
            val s = delegate.createSocket(address, port, localAddress, localPort)
            vpnService.protect(s)
            return s
        }
    }

    private val bootstrapDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return try {
                // Use bootstrap IP for known DoH hostnames to avoid circular DNS resolution
                if (hostname.contains("cloudflare-dns.com", ignoreCase = true) ||
                    hostname.contains("1.1.1.1", ignoreCase = true)
                ) {
                    listOf(InetAddress.getByName(bootstrapIp))
                } else {
                    Dns.SYSTEM.lookup(hostname)
                }
            } catch (_: Exception) {
                listOf(InetAddress.getByName(bootstrapIp))
            }
        }
    }

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .socketFactory(protectedSocketFactory)
        .dns(bootstrapDns)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun processIpv4Packet(packet: ByteArray, length: Int): ByteArray? {
        if (length < 28) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null

        val ihlBytes = (packet[0].toInt() and 0x0F) * 4
        if (ihlBytes < 20 || length < ihlBytes + 8) return null

        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return null // UDP only

        val srcPort = ((packet[ihlBytes].toInt() and 0xFF) shl 8) or (packet[ihlBytes + 1].toInt() and 0xFF)
        val dstPort = ((packet[ihlBytes + 2].toInt() and 0xFF) shl 8) or (packet[ihlBytes + 3].toInt() and 0xFF)
        if (dstPort != 53) return null

        val udpLength = ((packet[ihlBytes + 4].toInt() and 0xFF) shl 8) or (packet[ihlBytes + 5].toInt() and 0xFF)
        val dnsOffset = ihlBytes + 8
        val dnsLength = minOf(udpLength - 8, length - dnsOffset)
        if (dnsLength < 12) return null

        val dnsQuery = packet.copyOfRange(dnsOffset, dnsOffset + dnsLength)
        val dnsResponse = resolveDnsOverHttps(dnsQuery) ?: return null

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)

        // Swap source and destination IP & ports for the response packet
        return buildIpv4UdpPacket(
            srcIp = dstIp,
            dstIp = srcIp,
            srcPort = dstPort,
            dstPort = srcPort,
            payload = dnsResponse
        )
    }

    private fun resolveDnsOverHttps(dnsQuery: ByteArray): ByteArray? {
        val cacheKey = extractCacheKey(dnsQuery)
        val now = System.currentTimeMillis()
        if (cacheKey != null) {
            val cached = dnsCache[cacheKey]
            if (cached != null && cached.expiresAtMs > now) {
                val copy = cached.responseWire.copyOf()
                // Rewrite Transaction ID (first 2 bytes) to match incoming query
                copy[0] = dnsQuery[0]
                copy[1] = dnsQuery[1]
                return copy
            }
        }

        val mediaType = "application/dns-message".toMediaType()
        val request = Request.Builder()
            .url(dohUrl)
            .header("Accept", "application/dns-message")
            .post(dnsQuery.toRequestBody(mediaType))
            .build()

        return try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bodyBytes = response.body?.bytes() ?: return null
                if (bodyBytes.size < 12) return null

                if (cacheKey != null) {
                    dnsCache[cacheKey] = CachedDnsEntry(
                        responseWire = bodyBytes.copyOf(),
                        expiresAtMs = now + 45_000L
                    )
                    if (dnsCache.size > 256) {
                        dnsCache.clear()
                    }
                }
                bodyBytes
            }
        } catch (_: IOException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun extractCacheKey(dnsQuery: ByteArray): String? {
        if (dnsQuery.size < 14) return null
        val qdCount = ((dnsQuery[4].toInt() and 0xFF) shl 8) or (dnsQuery[5].toInt() and 0xFF)
        if (qdCount < 1) return null
        // Cache key uses question section bytes (skipping 2-byte transaction ID)
        return dnsQuery.copyOfRange(2, dnsQuery.size).contentHashCode().toString()
    }

    private fun buildIpv4UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val ipHeaderLen = 20
        val udpLen = 8 + payload.size
        val totalLen = ipHeaderLen + udpLen
        val buffer = ByteBuffer.allocate(totalLen)

        // IPv4 Header
        buffer.put(0x45.toByte()) // Version 4, IHL 5
        buffer.put(0x00.toByte()) // TOS
        buffer.putShort(totalLen.toShort())
        buffer.putShort(0x0000.toShort()) // ID
        buffer.putShort(0x4000.toShort()) // Don't Fragment
        buffer.put(64.toByte()) // TTL
        buffer.put(17.toByte()) // Protocol UDP
        buffer.putShort(0.toShort()) // Checksum placeholder
        buffer.put(srcIp)
        buffer.put(dstIp)

        // UDP Header
        buffer.putShort(srcPort.toShort())
        buffer.putShort(dstPort.toShort())
        buffer.putShort(udpLen.toShort())
        buffer.putShort(0.toShort()) // UDP checksum placeholder
        buffer.put(payload)

        val packet = buffer.array()

        // Compute IPv4 Header Checksum
        val ipChecksum = computeChecksum(packet, 0, ipHeaderLen)
        packet[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
        packet[11] = (ipChecksum and 0xFF).toByte()

        // Compute UDP Checksum with IPv4 Pseudo-Header
        val udpChecksum = computeUdpChecksum(packet, srcIp, dstIp, ipHeaderLen, udpLen)
        packet[ipHeaderLen + 6] = ((udpChecksum ushr 8) and 0xFF).toByte()
        packet[ipHeaderLen + 7] = (udpChecksum and 0xFF).toByte()

        return packet
    }

    private fun computeChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < end) {
            sum += (data[i].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun computeUdpChecksum(
        packet: ByteArray,
        srcIp: ByteArray,
        dstIp: ByteArray,
        udpOffset: Int,
        udpLen: Int
    ): Int {
        var sum = 0L
        // Pseudo-header: srcIp, dstIp, zero+proto(17), udpLen
        sum += ((srcIp[0].toInt() and 0xFF) shl 8) or (srcIp[1].toInt() and 0xFF)
        sum += ((srcIp[2].toInt() and 0xFF) shl 8) or (srcIp[3].toInt() and 0xFF)
        sum += ((dstIp[0].toInt() and 0xFF) shl 8) or (dstIp[1].toInt() and 0xFF)
        sum += ((dstIp[2].toInt() and 0xFF) shl 8) or (dstIp[3].toInt() and 0xFF)
        sum += 17L // UDP protocol
        sum += udpLen.toLong()

        var i = udpOffset
        val end = udpOffset + udpLen
        while (i + 1 < end) {
            val word = ((packet[i].toInt() and 0xFF) shl 8) or (packet[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < end) {
            sum += (packet[i].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        val checksum = (sum.inv() and 0xFFFF).toInt()
        return if (checksum == 0) 0xFFFF else checksum
    }
}
