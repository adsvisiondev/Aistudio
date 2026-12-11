package com.example.model

import kotlinx.serialization.Serializable

enum class TunnelState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

enum class TunnelProtocol(
    val id: String,
    val displayEn: String,
    val displayFa: String,
    val badge: String
) {
    WARP_DOH(
        id = "warp_doh",
        displayEn = "WARP + Encrypted DoH",
        displayFa = "وارپ + DNS رمزنگاری‌شده",
        badge = "WARP+DoH"
    ),
    AMNEZIA_WG(
        id = "amnezia_wg",
        displayEn = "AmneziaWG Anti-DPI",
        displayFa = "آمنزیا WG ضد فیلترینگ",
        badge = "AWG 1.5"
    ),
    MASQUE_TLS_FRAG(
        id = "masque_tls_frag",
        displayEn = "MASQUE / TLS Fragment",
        displayFa = "مسک / تکه‌سازی TLS",
        badge = "MASQUE"
    ),
    DOH_STRICT(
        id = "doh_strict",
        displayEn = "Strict Zero-Leak DoH",
        displayFa = "تونل DoH ضد نشت",
        badge = "DoH-Strict"
    )
}

enum class DohProvider(
    val id: String,
    val titleEn: String,
    val titleFa: String,
    val url: String,
    val bootstrapIp: String
) {
    CLOUDFLARE(
        id = "cloudflare",
        titleEn = "Cloudflare 1.1.1.1",
        titleFa = "کلادفلر ۱.۱.۱.۱",
        url = "https://cloudflare-dns.com/dns-query",
        bootstrapIp = "1.1.1.1"
    ),
    CLOUDFLARE_SECURITY(
        id = "cloudflare_security",
        titleEn = "Cloudflare Security (Malware Block)",
        titleFa = "کلادفلر امنیتی (ضد بدافزار)",
        url = "https://security.cloudflare-dns.com/dns-query",
        bootstrapIp = "1.1.1.2"
    ),
    QUAD9(
        id = "quad9",
        titleEn = "Quad9 Encrypted DNS",
        titleFa = "کواد۹ (امنیت بالا)",
        url = "https://dns.quad9.net/dns-query",
        bootstrapIp = "9.9.9.9"
    ),
    GOOGLE(
        id = "google",
        titleEn = "Google Public DoH",
        titleFa = "گوگل DoH",
        url = "https://dns.google/dns-query",
        bootstrapIp = "8.8.8.8"
    ),
    ADGUARD(
        id = "adguard",
        titleEn = "AdGuard DNS-over-HTTPS",
        titleFa = "ادگارد (ضد تبلیغ و ردیاب)",
        url = "https://dns.adguard-dns.com/dns-query",
        bootstrapIp = "94.140.14.14"
    ),
    CUSTOM(
        id = "custom",
        titleEn = "Custom DoH Endpoint",
        titleFa = "آدرس DoH سفارشی",
        url = "https://1.1.1.1/dns-query",
        bootstrapIp = "1.1.1.1"
    )
}

data class RegionPreset(
    val id: String,
    val code: String,
    val nameFa: String,
    val nameEn: String,
    val strategyFa: String,
    val strategyEn: String,
    val recommendedProtocol: TunnelProtocol,
    val recommendedMtu: Int,
    val junkPacketCount: Int,
    val junkMinSize: Int,
    val junkMaxSize: Int,
    val candidateEndpoints: List<String>,
    val defaultPort: Int
)

object RegionPresets {
    val all: List<RegionPreset> = listOf(
        RegionPreset(
            id = "global_auto",
            code = "GL",
            nameFa = "اتصال هوشمند جهانی (همه کشورها)",
            nameEn = "Global Auto-Mesh",
            strategyFa = "انتخاب خودکار سریع‌ترین گره Anycast + DNS رمزنگاری‌شده",
            strategyEn = "Auto-select fastest Anycast node + Encrypted DoH",
            recommendedProtocol = TunnelProtocol.WARP_DOH,
            recommendedMtu = 1380,
            junkPacketCount = 3,
            junkMinSize = 40,
            junkMaxSize = 120,
            candidateEndpoints = listOf("162.159.192.1", "162.159.193.10", "188.114.96.1", "1.1.1.1"),
            defaultPort = 2408
        ),
        RegionPreset(
            id = "iran",
            code = "IR",
            nameFa = "ایران (ضد DPI و اسکن Clean IP)",
            nameEn = "Iran (Anti-DPI Clean IP)",
            strategyFa = "MTU 1280 + بسته‌های جعلی AmneziaWG + عبور از اختلال DNS",
            strategyEn = "MTU 1280 + AmneziaWG junk padding + Anti-DNS hijack",
            recommendedProtocol = TunnelProtocol.AMNEZIA_WG,
            recommendedMtu = 1280,
            junkPacketCount = 6,
            junkMinSize = 60,
            junkMaxSize = 240,
            candidateEndpoints = listOf("162.159.192.1", "162.159.193.5", "188.114.97.7", "188.114.98.12"),
            defaultPort = 2408
        ),
        RegionPreset(
            id = "uae_dubai",
            code = "AE",
            nameFa = "امارات / دبی (TLS و تماس امن)",
            nameEn = "UAE / Dubai (TLS & VoIP)",
            strategyFa = "تونل رمزنگاری TLS/MASQUE با پورت 443 و MTU بهینه 1340",
            strategyEn = "TLS/MASQUE Port 443 framing with tuned MTU 1340",
            recommendedProtocol = TunnelProtocol.MASQUE_TLS_FRAG,
            recommendedMtu = 1340,
            junkPacketCount = 3,
            junkMinSize = 40,
            junkMaxSize = 110,
            candidateEndpoints = listOf("162.159.195.1", "188.114.96.3", "104.16.132.229"),
            defaultPort = 443
        ),
        RegionPreset(
            id = "iraq",
            code = "IQ",
            nameFa = "عراق (مسیریابی کم‌تأخیر خاورمیانه)",
            nameEn = "Iraq (Low-Latency Anycast)",
            strategyFa = "مسیر Anycast بهینه با حفاظت کامل در برابر نشت IPv6 و DNS",
            strategyEn = "Low-latency Anycast path with full IPv6/DNS leak guard",
            recommendedProtocol = TunnelProtocol.WARP_DOH,
            recommendedMtu = 1360,
            junkPacketCount = 2,
            junkMinSize = 32,
            junkMaxSize = 96,
            candidateEndpoints = listOf("162.159.192.2", "188.114.97.1", "1.1.1.1"),
            defaultPort = 2408
        ),
        RegionPreset(
            id = "afghanistan",
            code = "AF",
            nameFa = "افغانستان (پایداری در شبکه‌های ناپایدار)",
            nameEn = "Afghanistan (Loss-Tolerant)",
            strategyFa = "MTU 1280 مقاوم در برابر افت بسته + تکرار هوشمند DoH",
            strategyEn = "Resilient MTU 1280 for packet loss + DoH retry engine",
            recommendedProtocol = TunnelProtocol.WARP_DOH,
            recommendedMtu = 1280,
            junkPacketCount = 4,
            junkMinSize = 40,
            junkMaxSize = 140,
            candidateEndpoints = listOf("162.159.193.1", "188.114.98.3", "1.0.0.1"),
            defaultPort = 2408
        ),
        RegionPreset(
            id = "mongolia",
            code = "MN",
            nameFa = "مغولستان (مسیر شرق آسیا)",
            nameEn = "Mongolia (East-Asia Route)",
            strategyFa = "اتصال پرسرعت شرق آسیا با رمزنگاری استاندارد WARP و DoH",
            strategyEn = "High-throughput East-Asia Anycast with WARP + DoH",
            recommendedProtocol = TunnelProtocol.WARP_DOH,
            recommendedMtu = 1400,
            junkPacketCount = 2,
            junkMinSize = 32,
            junkMaxSize = 80,
            candidateEndpoints = listOf("162.159.192.4", "188.114.99.2", "1.1.1.1"),
            defaultPort = 2408
        ),
        RegionPreset(
            id = "china",
            code = "CN",
            nameFa = "چین (عبور از GFW و تکه‌سازی TLS)",
            nameEn = "China (GFW Anti-Probing)",
            strategyFa = "مبهم‌سازی کامل ترافیک ضد-GFW + پورت 443 + MTU 1280",
            strategyEn = "Anti-probing TLS fragmentation + Port 443 + MTU 1280",
            recommendedProtocol = TunnelProtocol.MASQUE_TLS_FRAG,
            recommendedMtu = 1280,
            junkPacketCount = 7,
            junkMinSize = 80,
            junkMaxSize = 280,
            candidateEndpoints = listOf("162.159.195.2", "188.114.96.7", "104.16.133.229"),
            defaultPort = 443
        ),
        RegionPreset(
            id = "russia",
            code = "RU",
            nameFa = "روسیه (ضد فیلترینگ TSPU)",
            nameEn = "Russia (TSPU DPI Bypass)",
            strategyFa = "پارامترهای AmneziaWG ضد-TSPU + مبهم‌سازی هدر UDP",
            strategyEn = "TSPU DPI bypass with AmneziaWG header randomization",
            recommendedProtocol = TunnelProtocol.AMNEZIA_WG,
            recommendedMtu = 1280,
            junkPacketCount = 6,
            junkMinSize = 70,
            junkMaxSize = 260,
            candidateEndpoints = listOf("162.159.192.7", "188.114.97.10", "188.114.99.5"),
            defaultPort = 500
        ),
        RegionPreset(
            id = "ukraine",
            code = "UA",
            nameFa = "اوکراین (مسیر پرسرعت اروپا)",
            nameEn = "Ukraine (European Anycast)",
            strategyFa = "حداکثر سرعت تونل با MTU 1420 و DNS ضد بدافزار",
            strategyEn = "High-speed European Anycast MTU 1420 + Malware-blocking DoH",
            recommendedProtocol = TunnelProtocol.WARP_DOH,
            recommendedMtu = 1420,
            junkPacketCount = 2,
            junkMinSize = 32,
            junkMaxSize = 80,
            candidateEndpoints = listOf("162.159.192.1", "1.1.1.1", "9.9.9.9"),
            defaultPort = 2408
        )
    )

    fun findById(id: String): RegionPreset =
        all.firstOrNull { it.id == id } ?: all.first()
}

data class EndpointProbeResult(
    val host: String,
    val port: Int,
    val label: String,
    val regionTag: String,
    val latencyMs: Long?,
    val isReachable: Boolean,
    val testedAtMs: Long = System.currentTimeMillis()
)

data class NetworkTraceInfo(
    val ip: String = "",
    val countryCode: String = "",
    val colo: String = "",
    val warpStatus: String = "",
    val tlsVersion: String = "",
    val httpVersion: String = "",
    val fetchedAtMs: Long = 0L,
    val error: String? = null
)

data class AppSplitInfo(
    val packageName: String,
    val appName: String,
    val isBypassed: Boolean
)

data class VpnTelemetry(
    val state: TunnelState = TunnelState.DISCONNECTED,
    val connectedSinceMs: Long = 0L,
    val bytesIn: Long = 0L,
    val bytesOut: Long = 0L,
    val dnsQueriesResolved: Long = 0L,
    val dnsQueriesFailed: Long = 0L,
    val activeEndpoint: String = "cloudflare-dns.com",
    val activeProtocol: TunnelProtocol = TunnelProtocol.WARP_DOH,
    val activeRegionId: String = "global_auto",
    val activeMtu: Int = 1380,
    val isFullTunnel: Boolean = true,
    val isFailoverRunning: Boolean = false,
    val errorMessage: String? = null
)

@Serializable
sealed interface AppRoute {
    @Serializable
    data object Shield : AppRoute

    @Serializable
    data object Regions : AppRoute

    @Serializable
    data object Profiles : AppRoute

    @Serializable
    data object Settings : AppRoute
}
