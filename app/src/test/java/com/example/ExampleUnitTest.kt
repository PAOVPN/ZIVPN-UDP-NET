package com.example

import com.example.data.TunnelProtocol
import com.example.data.ZiVpnConfigParser
import com.example.data.ZiVpnServerNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun parseHysteriaUri_extractsHostPortAuthAndObfs() {
        val hyUri = "hysteria://sg.example.com:36712?auth=pass123&obfs=salamander#SG-Fast"
        val node = ZiVpnConfigParser.parse(hyUri).getOrThrow()

        assertEquals("sg.example.com", node.host)
        assertEquals(36712, node.port)
        assertEquals("pass123", node.password)
        assertEquals("salamander", node.obfs)
        assertEquals("SG-Fast", node.name)
        assertEquals(TunnelProtocol.HYSTERIA_UDP, node.protocol)
        assertTrue(node.isVip)
    }

    @Test
    fun parseSimpleUdpString_extractsHostPortAndPassword() {
        val raw = "198.51.100.12:5667@zivpnpass#MyCustom"
        val node = ZiVpnConfigParser.parse(raw).getOrThrow()

        assertEquals("198.51.100.12", node.host)
        assertEquals(5667, node.port)
        assertEquals("zivpnpass", node.password)
        assertEquals("MyCustom", node.name)
        assertEquals(TunnelProtocol.ZIVPN_UDP, node.protocol)
    }

    @Test
    fun parseEmptyConfig_returnsFailure() {
        val result = ZiVpnConfigParser.parse("   ")
        assertTrue(result.isFailure)
    }

    @Test
    fun serverNodeValidation_checksHostAndPortRange() {
        val valid = ZiVpnServerNode(
            id = "1",
            name = "Valid",
            countryCode = "TH",
            flagEmoji = "🇹🇭",
            host = "th.zivpn.net",
            port = 5667
        )
        val invalid = valid.copy(host = "", port = 5667)
        val invalidPort = valid.copy(port = 70000)

        assertTrue(valid.hasValidCredentials())
        assertFalse(invalid.hasValidCredentials())
        assertFalse(invalidPort.hasValidCredentials())
    }
}
