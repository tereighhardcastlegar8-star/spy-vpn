package com.spyvpn.android

import com.spyvpn.android.model.ProxyProtocol
import com.spyvpn.android.parser.ProxyUriParser
import com.spyvpn.android.util.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.Base64

class ProxyUriParserTest {

    @Test
    fun `parses VLESS Reality URI correctly`() {
        val uri = "vless://11111111-2222-3333-4444-555555555555@example.com:443?type=tcp&security=reality&sni=www.google.com&fp=chrome&pbk=abc123&sid=01#Germany%20Fast"
        val profile = ProxyUriParser.parseSingleUri(uri)
        assertNotNull(profile)
        assertEquals(ProxyProtocol.VLESS, profile!!.protocol)
        assertEquals("Germany Fast", profile.name)
        assertEquals("example.com", profile.address)
        assertEquals(443, profile.port)
        assertEquals("reality", profile.security)
        assertEquals("abc123", profile.publicKey)
        assertEquals("01", profile.shortId)
    }

    @Test
    fun `parses VMess Base64 URI correctly`() {
        val json = """{"v":"2","ps":"US Node","add":"us.example.com","port":"8443","id":"aaaa-bbbb","net":"ws","tls":"tls","sni":"us.example.com"}"""
        val b64 = Base64.getEncoder().encodeToString(json.toByteArray())
        val profile = ProxyUriParser.parseSingleUri("vmess://$b64")
        assertNotNull(profile)
        assertEquals(ProxyProtocol.VMESS, profile!!.protocol)
        assertEquals("US Node", profile.name)
        assertEquals("us.example.com", profile.address)
        assertEquals(8443, profile.port)
        assertEquals("ws", profile.network)
    }

    @Test
    fun `parses Trojan and Hysteria2 URIs`() {
        val trojan = ProxyUriParser.parseSingleUri("trojan://secretpass@tr.example.com:443?sni=tr.example.com#TrojanNode")
        assertNotNull(trojan)
        assertEquals(ProxyProtocol.TROJAN, trojan!!.protocol)
        assertEquals("secretpass", trojan.uuidOrPassword)

        val hy2 = ProxyUriParser.parseSingleUri("hy2://auth123@hy.example.com:443?sni=hy.example.com#Hy2Node")
        assertNotNull(hy2)
        assertEquals(ProxyProtocol.HYSTERIA2, hy2!!.protocol)
        assertEquals("udp", hy2.network)
    }

    @Test
    fun `parses base64 subscription payload and userinfo header`() {
        val rawLines = listOf(
            "vless://uuid1@n1.example.com:443#Node1",
            "trojan://pass2@n2.example.com:443#Node2"
        ).joinToString("\n")
        val encoded = Base64.getEncoder().encodeToString(rawLines.toByteArray())
        val profiles = ProxyUriParser.parseSubscriptionPayload(encoded, "sub-1")
        assertEquals(2, profiles.size)
        assertEquals("sub-1", profiles[0].subscriptionId)

        val meta = ProxyUriParser.parseUserInfoHeader("upload=1048576; download=2097152; total=10737418240; expire=1798761600")
        assertEquals(1048576L, meta.uploadBytes)
        assertEquals(2097152L, meta.downloadBytes)
        assertEquals(10737418240L, meta.totalBytes)
        assertEquals(1798761600L, meta.expireTimestampSec)
    }

    @Test
    fun `formats bytes and duration cleanly`() {
        assertEquals("1.0 MB", FormatUtils.formatBytes(1024L * 1024L))
        assertEquals("01:01:05", FormatUtils.formatDuration(3665_000L))
    }

    @Test
    fun `builds valid Xray TUN config for VLESS Reality`() {
        val uri = "vless://11111111-2222-3333-4444-555555555555@example.com:443?type=tcp&security=reality&sni=www.google.com&fp=chrome&pbk=abc123&sid=01#Germany"
        val profile = ProxyUriParser.parseSingleUri(uri)!!
        val json = com.spyvpn.android.parser.XrayConfigBuilder.build(profile, com.spyvpn.android.model.AppSettings())
        assert(json.contains("\"protocol\":\"tun\""))
        assert(json.contains("\"protocol\":\"vless\""))
        assert(json.contains("\"address\":\"example.com\""))
        assert(!json.contains("\"vnext\""))
        assert(json.contains("\"realitySettings\""))
        assert(json.contains("\"publicKey\":\"abc123\""))
    }
}
