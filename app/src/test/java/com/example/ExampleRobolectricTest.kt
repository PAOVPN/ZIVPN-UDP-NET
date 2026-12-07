package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.TunnelProtocol
import com.example.data.VpnSettings
import com.example.data.ZiVpnConfigParser
import com.example.data.ZiVpnServerNode
import com.example.vpn.HysteriaCoreBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches ZIVPN UDP NET`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("ZIVPN UDP NET", appName)
    }

    @Test
    fun `parse JSON VIP config extracts server auth and obfs`() {
        val raw = """
            {
              "name": "Thailand VIP UDP",
              "server": "103.45.67.89:5667",
              "auth": "vip_secret",
              "obfs": "zivpn",
              "protocol": "UDP"
            }
        """.trimIndent()

        val result = ZiVpnConfigParser.parse(raw)
        assertTrue(result.isSuccess)
        val node = result.getOrThrow()
        assertEquals("Thailand VIP UDP", node.name)
        assertEquals("103.45.67.89", node.host)
        assertEquals(5667, node.port)
        assertEquals("vip_secret", node.password)
        assertEquals("zivpn", node.obfs)
        assertEquals(TunnelProtocol.ZIVPN_UDP, node.protocol)
        assertTrue(node.isVip)
    }

    @Test
    fun `parse hysteria URI and simple udp string`() {
        val hyUri = "hysteria://sg.example.com:36712?auth=pass123&obfs=salamander#SG-Fast"
        val hyNode = ZiVpnConfigParser.parse(hyUri).getOrThrow()
        assertEquals("sg.example.com", hyNode.host)
        assertEquals(36712, hyNode.port)
        assertEquals("pass123", hyNode.password)
        assertEquals("salamander", hyNode.obfs)
        assertEquals("SG-Fast", hyNode.name)

        val simple = "198.51.100.12:5667@zivpnpass#MyCustom"
        val simpleNode = ZiVpnConfigParser.parse(simple).getOrThrow()
        assertEquals("198.51.100.12", simpleNode.host)
        assertEquals(5667, simpleNode.port)
        assertEquals("zivpnpass", simpleNode.password)
        assertEquals("MyCustom", simpleNode.name)
    }

    @Test
    fun `hysteria core bridge writes valid runtime config file`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bridge = HysteriaCoreBridge(context)
        val node = ZiVpnServerNode(
            id = "test",
            name = "Test Node",
            countryCode = "TH",
            flagEmoji = "🇹🇭",
            host = "th.zivpn.test",
            port = 5667,
            portRange = "6000-19999",
            password = "secret",
            obfs = "zivpn"
        )
        val file = bridge.writeRuntimeConfig(node, VpnSettings())
        assertTrue(file.exists())
        val content = file.readText()
        assertTrue(content.contains("th.zivpn.test:6000-19999"))
        assertTrue(content.contains("127.0.0.1:10808"))
    }
}
