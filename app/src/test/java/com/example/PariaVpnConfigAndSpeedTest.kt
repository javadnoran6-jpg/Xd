package com.example

import com.example.model.DnsPreset
import com.example.model.SpeedOptimizationMode
import com.example.vpn.SpeedTestManager
import com.example.vpn.WireGuardConfigOptimizer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PariaVpnConfigAndSpeedTest {

    // Test-only dummy WireGuard keypair generated purely for parser validation (not a real server)
    private val sampleValidConfig = """
        [Interface]
        PrivateKey = yAnz5TF+lXXJte14tji3zlMNq+hd2rYUIgJBgB3fBmk=
        Address = 10.66.66.2/32

        [Peer]
        PublicKey = xTIBA5rboUvnH4htodjb6e697QjLERt1NAB4mZqp8Dg=
        Endpoint = 198.51.100.10:51820
        AllowedIPs = 0.0.0.0/0, ::/0
    """.trimIndent()

    @Test
    fun optimizeConfig_appliesMtuDnsAndKeepalive() {
        val result = WireGuardConfigOptimizer.optimizeConfig(
            rawConfig = sampleValidConfig,
            optimizationMode = SpeedOptimizationMode.LOW_PING_MOBILE,
            dnsPreset = DnsPreset.CLOUDFLARE
        )
        assertTrue(result.isSuccess)
        val config = result.getOrThrow()
        assertEquals(1280, config.`interface`.mtu.orElse(-1))
        assertEquals(15, config.peers.first().persistentKeepalive.orElse(-1))
        assertTrue(config.`interface`.dnsServers.any { it.hostAddress == "1.1.1.1" })
    }

    @Test
    fun extractEndpointInfo_parsesHostAndPort() {
        val info = WireGuardConfigOptimizer.extractEndpointInfo(sampleValidConfig)
        assertEquals("198.51.100.10", info.host)
        assertEquals(51820, info.port)
    }

    @Test
    fun validateAndParse_rejectsBlankConfig() {
        val result = WireGuardConfigOptimizer.validateAndParse("   ")
        assertTrue(result.isFailure)
    }

    @Test
    fun measurePing_returnsErrorOnBlankHostWithoutFabricatingLatency() = runTest {
        val manager = SpeedTestManager()
        val measurement = manager.measurePing("", 51820)
        assertNull(measurement.avgMs)
        assertTrue(!measurement.error.isNullOrBlank())
    }
}
