package com.example

import com.example.vpn.WarpProvisioner
import com.example.vpn.WireGuardConfigOptimizer
import com.wireguard.crypto.KeyPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WarpProvisionerTest {

    @Test
    fun buildWireGuardConfigFromResponse_producesValidWireGuardConfig() {
        val keyPair = KeyPair()
        val sampleWarpResponse = """
            {
              "config": {
                "interface": {
                  "addresses": {
                    "v4": "172.16.0.2",
                    "v6": "2606:4700:110:8a12::2"
                  }
                },
                "peers": [
                  {
                    "public_key": "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=",
                    "endpoint": {
                      "v4": "162.159.192.1:2408",
                      "host": "engage.cloudflareclient.com:2408"
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val conf = WarpProvisioner.buildWireGuardConfigFromResponse(
            jsonText = sampleWarpResponse,
            privateKeyB64 = keyPair.privateKey.toBase64()
        )
        val parsed = WireGuardConfigOptimizer.validateAndParse(conf)
        assertTrue(parsed.isSuccess)
        val info = WireGuardConfigOptimizer.extractEndpointInfo(conf)
        assertEquals("162.159.192.1", info.host)
        assertEquals(2408, info.port)
    }

    @Test
    fun buildCarrierPoolFromBaseConfig_generatesFourValidCarrierConfigs() {
        val keyPair = KeyPair()
        val baseConf = """
            [Interface]
            PrivateKey = ${keyPair.privateKey.toBase64()}
            Address = 172.16.0.2/32
            DNS = 1.1.1.1, 1.0.0.1
            MTU = 1280

            [Peer]
            PublicKey = bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo=
            Endpoint = 162.159.192.1:2408
            AllowedIPs = 0.0.0.0/0, ::/0
            PersistentKeepalive = 25
        """.trimIndent()

        val ranked = listOf(
            "162.159.192.1" to 42,
            "162.159.193.5" to 51,
            "188.114.96.1" to 59,
            "188.114.99.2" to 64
        )
        val pool = WarpProvisioner.buildCarrierPoolFromBaseConfig(baseConf, ranked)
        assertEquals(4, pool.size)
        assertEquals(listOf(2408, 500, 4500, 1701), pool.map { it.port })
        assertEquals(listOf(42, 51, 59, 64), pool.map { it.pingMs })

        pool.forEachIndexed { idx, node ->
            val parsed = WireGuardConfigOptimizer.validateAndParse(node.configText)
            assertTrue("Node ${node.id} should parse", parsed.isSuccess)
            val info = WireGuardConfigOptimizer.extractEndpointInfo(node.configText)
            assertEquals(ranked[idx].first, info.host)
            assertEquals(node.port, info.port)
        }
    }
}
