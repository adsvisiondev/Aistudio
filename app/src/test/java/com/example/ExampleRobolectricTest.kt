package com.example

import android.content.Context
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AegisDatabase
import com.example.data.local.WarpProfileEntity
import com.example.data.local.WarpProfileRepository
import com.example.model.RegionPresets
import com.example.model.TunnelProtocol
import com.example.network.WarpNetworkEngine
import com.example.vpn.AmneziaWarpController
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.amnezia.awg.config.Config
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as RoboConfig
import java.io.BufferedReader
import java.io.StringReader

@RunWith(RobolectricTestRunner::class)
@RoboConfig(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Aegis Warp`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Aegis Warp", context.getString(R.string.app_name))
    }

    @Test
    fun `all requested regional presets are configured`() {
        val ids = RegionPresets.all.map { it.id }.toSet()
        assertTrue(
            ids.containsAll(
                listOf(
                    "global_auto",
                    "iran",
                    "uae_dubai",
                    "iraq",
                    "afghanistan",
                    "mongolia",
                    "china",
                    "russia",
                    "ukraine"
                )
            )
        )
    }

    @Test
    fun `x25519 keypair generates valid 32-byte base64 keys`() {
        val (priv1, pub1) = WarpNetworkEngine.generateWireGuardKeyPair()
        val (priv2, pub2) = WarpNetworkEngine.generateWireGuardKeyPair()
        assertEquals(32, Base64.decode(priv1, Base64.NO_WRAP).size)
        assertEquals(32, Base64.decode(pub1, Base64.NO_WRAP).size)
        assertNotEquals(priv1, priv2)
        assertNotEquals(pub1, pub2)
    }

    @Test
    fun `amneziawg config builder produces valid native Config for Iran anti-DPI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = AmneziaWarpController(context)
        val (privKey, pubKey) = WarpNetworkEngine.generateWireGuardKeyPair()
        val (_, peerPub) = WarpNetworkEngine.generateWireGuardKeyPair()
        val iranPreset = RegionPresets.findById("iran")

        val profile = WarpProfileEntity(
            id = 1L,
            name = "WARP IR",
            protocolId = TunnelProtocol.AMNEZIA_WG.id,
            regionId = iranPreset.id,
            privateKey = privKey,
            publicKey = pubKey,
            peerPublicKey = peerPub,
            endpointHost = "162.159.192.1",
            endpointPort = 2408,
            addressV4 = "172.16.0.2/32",
            addressV6 = "fd01:db8:1111::2/128",
            mtu = 1280,
            jc = 6,
            jmin = 60,
            jmax = 240,
            s1 = 0,
            s2 = 0,
            dohUrl = "https://cloudflare-dns.com/dns-query",
            warpClientId = "test-client",
            licenseKey = "",
            isActive = true
        )

        val conf = controller.buildConfigString(
            profile = profile,
            region = iranPreset,
            protocol = TunnelProtocol.AMNEZIA_WG,
            dnsIp = "1.1.1.1",
            mtu = 1280,
            ipv6Guard = true,
            bypassedPackages = setOf("com.example.bank"),
            endpointHost = "162.159.192.1",
            endpointPort = 2408
        )

        val parsed = Config.parse(BufferedReader(StringReader(conf)))
        val iface = parsed.getInterface()
        assertEquals(1280, iface.mtu.get())
        assertEquals(6, iface.junkPacketCount.get())
        assertTrue(iface.excludedApplications.contains("com.example.bank"))
        assertEquals(1, parsed.peers.size)
    }

    @Test
    fun `wireguard amnezia conf import and export roundtrip works`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AegisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = WarpProfileRepository(context, db.warpDao())
            val sampleConf = """
                [Interface]
                PrivateKey = AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=
                Address = 172.16.0.2/32, fd01:db8:1111::2/128
                MTU = 1280
                Jc = 6
                Jmin = 60
                Jmax = 240
                S1 = 15
                S2 = 24

                [Peer]
                PublicKey = bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=
                Endpoint = 162.159.192.1:2408
            """.trimIndent()

            val result = repo.importWireGuardConf(sampleConf, "Test Iran AWG")
            assertTrue(result.isSuccess)
            val profiles = repo.allProfiles.first()
            assertEquals(1, profiles.size)
            val profile = profiles.first()
            assertEquals(1280, profile.mtu)
            assertEquals(6, profile.jc)
            val exported = repo.exportAsWireGuardConf(profile)
            assertTrue(exported.contains("Jc = 6"))
            assertTrue(exported.contains("Endpoint = 162.159.192.1:2408"))
        } finally {
            db.close()
        }
    }
}
