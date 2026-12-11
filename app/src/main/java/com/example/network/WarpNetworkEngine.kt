package com.example.network

import android.util.Base64
import com.example.model.EndpointProbeResult
import com.example.model.NetworkTraceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class WarpRegistrationResult(
    val clientId: String,
    val privateKey: String,
    val publicKey: String,
    val peerPublicKey: String,
    val endpointHost: String,
    val endpointPort: Int,
    val addressV4: String,
    val addressV6: String,
    val licenseKey: String,
    val accountType: String
)

object WarpNetworkEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    /**
     * Pure-Kotlin RFC 7748 Curve25519 (X25519) keypair generator for WireGuard/WARP.
     */
    fun generateWireGuardKeyPair(): Pair<String, String> {
        val random = SecureRandom()
        val privateBytes = ByteArray(32)
        random.nextBytes(privateBytes)
        // Clamp scalar per Curve25519 / WireGuard spec
        privateBytes[0] = (privateBytes[0].toInt() and 248).toByte()
        privateBytes[31] = (privateBytes[31].toInt() and 127).toByte()
        privateBytes[31] = (privateBytes[31].toInt() or 64).toByte()

        val publicBytes = x25519BasePointMultiply(privateBytes)
        val privB64 = Base64.encodeToString(privateBytes, Base64.NO_WRAP)
        val pubB64 = Base64.encodeToString(publicBytes, Base64.NO_WRAP)
        return privB64 to pubB64
    }

    private fun x25519BasePointMultiply(scalarBytes: ByteArray): ByteArray {
        val p = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
        val a24 = BigInteger.valueOf(121665)
        val baseU = BigInteger.valueOf(9)

        var x1 = baseU
        var x2 = BigInteger.ONE
        var z2 = BigInteger.ZERO
        var x3 = baseU
        var z3 = BigInteger.ONE
        var swap = 0

        for (t in 254 downTo 0) {
            val byteIndex = t / 8
            val bitIndex = t % 8
            val kT = (scalarBytes[byteIndex].toInt() ushr bitIndex) and 1
            swap = swap xor kT
            if (swap != 0) {
                val tx = x2; x2 = x3; x3 = tx
                val tz = z2; z2 = z3; z3 = tz
            }
            swap = kT

            val a = x2.add(z2).mod(p)
            val aa = a.multiply(a).mod(p)
            val b = x2.subtract(z2).mod(p)
            val bb = b.multiply(b).mod(p)
            val e = aa.subtract(bb).mod(p)
            val c = x3.add(z3).mod(p)
            val d = x3.subtract(z3).mod(p)
            val da = d.multiply(a).mod(p)
            val cb = c.multiply(b).mod(p)

            val daPlusCb = da.add(cb).mod(p)
            x3 = daPlusCb.multiply(daPlusCb).mod(p)
            val daMinusCb = da.subtract(cb).mod(p)
            z3 = x1.multiply(daMinusCb.multiply(daMinusCb).mod(p)).mod(p)
            x2 = aa.multiply(bb).mod(p)
            z2 = e.multiply(aa.add(a24.multiply(e)).mod(p)).mod(p)
        }
        if (swap != 0) {
            x2 = x3
            z2 = z3
        }
        val result = x2.multiply(z2.modInverse(p)).mod(p)
        val be = result.toByteArray()
        val out = ByteArray(32)
        // Convert BigInteger big-endian to little-endian 32 bytes
        var outIdx = 0
        for (i in be.indices.reversed()) {
            if (outIdx < 32) {
                out[outIdx++] = be[i]
            }
        }
        return out
    }

    /**
     * Registers a real Cloudflare WARP client device profile via Cloudflare's client API.
     */
    suspend fun registerWarpDevice(): Result<WarpRegistrationResult> = withContext(Dispatchers.IO) {
        runCatching {
            val (privateKey, publicKey) = generateWireGuardKeyPair()
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val payload = JSONObject().apply {
                put("key", publicKey)
                put("install_id", "")
                put("fcm_token", "")
                put("tos", sdf.format(Date()))
                put("model", android.os.Build.MODEL.ifBlank { "Android" })
                put("serial_number", "")
                put("type", "Android")
                put("locale", "en_US")
            }

            val mediaType = "application/json; charset=utf-8".toMediaType()
            val request = Request.Builder()
                .url("https://api.cloudflareclient.com/v0a2158/reg")
                .header("User-Agent", "okhttp/3.12.1")
                .header("Content-Type", "application/json; charset=UTF-8")
                .post(payload.toString().toRequestBody(mediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}: ${body.take(160)}")
                }
                val json = JSONObject(body)
                val clientId = json.optString("id")
                val config = json.getJSONObject("config")
                val peers = config.getJSONArray("peers")
                val peer = peers.getJSONObject(0)
                val peerPublicKey = peer.getString("public_key")
                val endpointObj = peer.getJSONObject("endpoint")
                val v4Endpoint = endpointObj.optString("v4", "162.159.192.1:2408")
                val hostPort = v4Endpoint.split(":")
                val endpointHost = hostPort.firstOrNull()?.ifBlank { "162.159.192.1" } ?: "162.159.192.1"
                val endpointPort = hostPort.getOrNull(1)?.toIntOrNull() ?: 2408

                val iface = config.getJSONObject("interface")
                val addresses = iface.getJSONObject("addresses")
                val addrV4 = addresses.optString("v4", "172.16.0.2")
                val addrV6 = addresses.optString("v6", "fd01:db8:1111::2")

                val account = json.optJSONObject("account")
                val license = account?.optString("license").orEmpty()
                val accountType = account?.optString("account_type", "free").orEmpty()

                WarpRegistrationResult(
                    clientId = clientId,
                    privateKey = privateKey,
                    publicKey = publicKey,
                    peerPublicKey = peerPublicKey,
                    endpointHost = endpointHost,
                    endpointPort = endpointPort,
                    addressV4 = "$addrV4/32",
                    addressV6 = "$addrV6/128",
                    licenseKey = license,
                    accountType = accountType
                )
            }
        }
    }

    /**
     * Fetches real live network trace from Cloudflare's trace endpoint.
     */
    suspend fun fetchLiveNetworkTrace(): NetworkTraceInfo = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://1.1.1.1/cdn-cgi/trace")
                .header("User-Agent", "AegisWarp/1.0")
                .get()
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext NetworkTraceInfo(error = "HTTP ${resp.code}")
                }
                val text = resp.body?.string().orEmpty()
                val map = text.lines()
                    .mapNotNull { line ->
                        val idx = line.indexOf('=')
                        if (idx > 0) line.substring(0, idx) to line.substring(idx + 1) else null
                    }
                    .toMap()

                NetworkTraceInfo(
                    ip = map["ip"].orEmpty(),
                    countryCode = map["loc"].orEmpty(),
                    colo = map["colo"].orEmpty(),
                    warpStatus = map["warp"].orEmpty(),
                    tlsVersion = map["tls"].orEmpty(),
                    httpVersion = map["http"].orEmpty(),
                    fetchedAtMs = System.currentTimeMillis()
                )
            }
        } catch (e: Exception) {
            NetworkTraceInfo(
                fetchedAtMs = System.currentTimeMillis(),
                error = e.localizedMessage ?: "Network unreachable"
            )
        }
    }

    /**
     * Measures real TCP socket reachability and handshake latency across global WARP & DoH endpoints.
     */
    suspend fun scanGlobalEndpoints(): List<EndpointProbeResult> = coroutineScope {
        val candidates = listOf(
            Triple("162.159.192.1", 443, "WARP Anycast Primary (TLS 443)") to "Global / IR / IQ",
            Triple("162.159.193.10", 443, "WARP Anycast Secondary (443)") to "IR / AF / MN",
            Triple("162.159.195.1", 443, "WARP MASQUE Edge (443)") to "AE (Dubai) / CN",
            Triple("188.114.96.1", 443, "Cloudflare Edge EU-MENA") to "AE / UA / IQ",
            Triple("188.114.97.7", 443, "Cloudflare Clean IP Node B") to "IR / RU",
            Triple("188.114.98.12", 443, "Cloudflare Clean IP Node C") to "IR / AF / CN",
            Triple("188.114.99.2", 443, "Cloudflare East-Asia Edge") to "MN / CN / RU",
            Triple("1.1.1.1", 443, "Cloudflare DoH 1.1.1.1") to "Global DoH",
            Triple("9.9.9.9", 443, "Quad9 Secure DoH") to "Global / UA",
            Triple("8.8.8.8", 443, "Google Encrypted DoH") to "Global Fallback"
        )

        candidates.map { (triple, regionTag) ->
            async(Dispatchers.IO) {
                val (host, port, label) = triple
                val latency = measureTcpConnectMs(host, port)
                EndpointProbeResult(
                    host = host,
                    port = port,
                    label = label,
                    regionTag = regionTag,
                    latencyMs = latency,
                    isReachable = latency != null
                )
            }
        }.awaitAll().sortedWith(
            compareBy<EndpointProbeResult> { !it.isReachable }
                .thenBy { it.latencyMs ?: Long.MAX_VALUE }
        )
    }

    private fun measureTcpConnectMs(host: String, port: Int): Long? {
        return try {
            val startNs = System.nanoTime()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 2200)
            }
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            elapsedMs.coerceAtLeast(1L)
        } catch (_: Exception) {
            null
        }
    }
}
