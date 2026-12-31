package com.example

import com.example.data.TunnelProtocol
import com.example.data.VpnSettings
import com.example.data.ZiVpnConfigParser
import com.example.data.ZiVpnServerNode
import com.example.ui.ZiVpnViewModel
import com.example.vpn.HysteriaCoreBridge
import com.example.vpn.Socks5PacketUtils
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun parseServerManifestJson_extractsVersionNoticeAndLockedServer() {
        val manifestJson = """
            {
              "version": 1,
              "notice": "ဆာဗာအသစ်များ Update လုပ်ပြီးပါပြီ (Version 1)",
              "servers": [
                {
                  "id": "sg_vip_1",
                  "name": "Singapore VIP 1 (Gaming)",
                  "flag": "🇸🇬",
                  "host": "vps.hiinternetvps.xyz",
                  "port": 5667,
                  "port_range": "6000-19999",
                  "password": "your_secret_password",
                  "obfs": "zivpn",
                  "is_locked": true
                }
              ]
            }
        """.trimIndent()

        val outcome = ZiVpnConfigParser.parseAny(manifestJson).getOrThrow()
        assertTrue(outcome is ZiVpnConfigParser.ImportOutcome.Manifest)
        val payload = (outcome as ZiVpnConfigParser.ImportOutcome.Manifest).payload

        assertEquals(1, payload.version)
        assertEquals("ဆာဗာအသစ်များ Update လုပ်ပြီးပါပြီ (Version 1)", payload.notice)
        assertEquals(1, payload.servers.size)

        val server = payload.servers.first()
        assertEquals("sg_vip_1", server.id)
        assertEquals("Singapore VIP 1 (Gaming)", server.name)
        assertEquals("🇸🇬", server.flagEmoji)
        assertEquals("vps.hiinternetvps.xyz", server.host)
        assertEquals(5667, server.port)
        assertEquals("6000-19999", server.portRange)
        assertEquals("your_secret_password", server.password)
        assertEquals("zivpn", server.obfs)
        assertTrue(server.isLocked)
        assertTrue(server.isVip)
    }

    @Test
    fun parseServerManifestJson_defaultsIsLockedToTrueWhenOmitted() {
        val manifestJson = """
            {
              "version": 2,
              "notice": "Updated nodes",
              "servers": [
                {
                  "name": "Thailand UDP VIP",
                  "flag": "🇹🇭",
                  "host": "th.example.com",
                  "port": 5667,
                  "port_range": "6000-19999",
                  "password": "secret",
                  "obfs": "zivpn"
                }
              ]
            }
        """.trimIndent()

        val outcome = ZiVpnConfigParser.parseAny(manifestJson).getOrThrow()
        assertTrue(outcome is ZiVpnConfigParser.ImportOutcome.Manifest)
        val payload = (outcome as ZiVpnConfigParser.ImportOutcome.Manifest).payload
        assertEquals(2, payload.version)
        val server = payload.servers.first()
        assertTrue(server.isLocked)
        assertTrue(server.id.isNotBlank())
    }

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

    @Test
    fun adminPasswordValidation_acceptsOnlyExactHardcodedPassword() {
        assertTrue(ZiVpnViewModel.isValidAdminPassword("HiInternetPAO28"))
        assertFalse(ZiVpnViewModel.isValidAdminPassword(""))
        assertFalse(ZiVpnViewModel.isValidAdminPassword("hiinternetpao28"))
        assertFalse(ZiVpnViewModel.isValidAdminPassword("HiInternetPAO28 "))
        assertFalse(ZiVpnViewModel.isValidAdminPassword("wrong_password"))
    }

    @Test
    fun exportManifestJson_producesValidConfigJsonRoundTrip() {
        val node = ZiVpnServerNode(
            id = "sg_vip_1",
            name = "Singapore VIP 1 (Gaming)",
            countryCode = "SG",
            flagEmoji = "🇸🇬",
            host = "vps.hiinternetvps.xyz",
            port = 5667,
            portRange = "6000-19999",
            password = "your_secret_password",
            obfs = "zivpn",
            isCustom = true,
            isLocked = true
        )

        val exported = ZiVpnConfigParser.exportManifestJson(
            version = 3,
            notice = "New VIP server added",
            servers = listOf(node)
        )
        val parsed = ZiVpnConfigParser.parseManifest(exported).getOrThrow()

        assertEquals(3, parsed.version)
        assertEquals("New VIP server added", parsed.notice)
        assertEquals(1, parsed.servers.size)
        val decoded = parsed.servers.first()
        assertEquals("sg_vip_1", decoded.id)
        assertEquals("Singapore VIP 1 (Gaming)", decoded.name)
        assertEquals("🇸🇬", decoded.flagEmoji)
        assertEquals("vps.hiinternetvps.xyz", decoded.host)
        assertEquals(5667, decoded.port)
        assertEquals("6000-19999", decoded.portRange)
        assertEquals("your_secret_password", decoded.password)
        assertEquals("zivpn", decoded.obfs)
        assertTrue(decoded.isLocked)
    }

    @Test
    fun hysteriaRuntimeConfigJson_bindsSocks5Port1080AndPortHopping() {
        val node = ZiVpnServerNode(
            id = "sg_vip_1",
            name = "Singapore VIP 1",
            countryCode = "SG",
            flagEmoji = "🇸🇬",
            host = "vps.hiinternetvps.xyz",
            port = 5667,
            portRange = "6000-19999",
            password = "secret_password",
            obfs = "zivpn",
            isLocked = true
        )
        val hoppingJson = HysteriaCoreBridge.buildRuntimeConfigJson(
            node = node,
            settings = VpnSettings(portHoppingEnabled = true, upSpeedMbps = 40, downSpeedMbps = 80)
        )
        assertTrue(hoppingJson.contains("\"server\": \"vps.hiinternetvps.xyz:6000-19999\""))
        assertTrue(hoppingJson.contains("\"listen\": \"127.0.0.1:1080\""))
        assertTrue(hoppingJson.contains("\"obfs\": \"zivpn\""))
        assertTrue(hoppingJson.contains("\"auth\": \"secret_password\""))

        val singlePortJson = HysteriaCoreBridge.buildRuntimeConfigJson(
            node = node,
            settings = VpnSettings(portHoppingEnabled = false)
        )
        assertTrue(singlePortJson.contains("\"server\": \"vps.hiinternetvps.xyz:5667\""))

        val sanitized = HysteriaCoreBridge.sanitizeLogLine(
            "connected to vps.hiinternetvps.xyz auth=secret_password",
            node
        )
        assertFalse(sanitized.contains("vps.hiinternetvps.xyz"))
        assertFalse(sanitized.contains("secret_password"))
        assertTrue(sanitized.contains("[protected-host]"))
        assertTrue(sanitized.contains("***"))
    }

    @Test
    fun socks5UdpAndTcpPacketBuilders_produceValidHeadersAndChecksums() {
        val srcIp = byteArrayOf(10, 0, 0, 2)
        val dstIp = byteArrayOf(8, 8, 8, 8)
        val payload = byteArrayOf(0x12, 0x34, 0x01, 0x00, 0x00, 0x01)

        val wrapped = Socks5PacketUtils.wrapSocks5UdpDatagram(dstIp, 53, payload)
        assertEquals(16, wrapped.size)
        val unwrapped = Socks5PacketUtils.unwrapSocks5UdpPayload(wrapped, wrapped.size)
        assertArrayEquals(payload, unwrapped)

        val tcpPkt = Socks5PacketUtils.buildIpv4TcpPacket(
            srcIp = dstIp,
            dstIp = srcIp,
            srcPort = 443,
            dstPort = 51234,
            seqNum = 100L,
            ackNum = 200L,
            flags = Socks5PacketUtils.FLAG_PSH or Socks5PacketUtils.FLAG_ACK,
            payload = payload
        )
        // Verifying ones-complement checksum over header including checksum field yields 0
        assertEquals(0, Socks5PacketUtils.onesComplementChecksum(tcpPkt, 0, 20))
        assertEquals(0, Socks5PacketUtils.computeTcpChecksum(dstIp, srcIp, tcpPkt, 20, tcpPkt.size - 20))
    }
}
