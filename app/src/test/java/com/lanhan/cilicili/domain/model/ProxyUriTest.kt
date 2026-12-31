package com.lanhan.cilicili.domain.model

import com.lanhan.cilicili.data.network.HttpClientFactory
import com.lanhan.cilicili.ui.components.WebViewProxySupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyUriTest {

    data class UriCase(
        val name: String,
        val config: ProxyConfig,
        val expectedUri: String?,
        val expectedSocketHost: String,
    )

    @Test
    fun `proxy uri matrix covers ipv4 ipv6 http socks auth and invalid hosts`() {
        val cases = listOf(
            UriCase("http-ipv4", ProxyConfig(ProxyMode.HTTP, "127.0.0.1", 7890), "http://127.0.0.1:7890", "127.0.0.1"),
            UriCase("socks-ipv4", ProxyConfig(ProxyMode.SOCKS5, "127.0.0.1", 1080), "socks5://127.0.0.1:1080", "127.0.0.1"),
            UriCase("http-hostname", ProxyConfig(ProxyMode.HTTP, "proxy.example.com", 8080), "http://proxy.example.com:8080", "proxy.example.com"),
            UriCase("http-auth", ProxyConfig(ProxyMode.HTTP, "127.0.0.1", 7890, "u", "p"), "http://127.0.0.1:7890", "127.0.0.1"),
            UriCase("ipv6-unbracketed", ProxyConfig(ProxyMode.HTTP, "2001:db8::1", 8080), "http://[2001:db8::1]:8080", "2001:db8::1"),
            UriCase("ipv6-bracketed", ProxyConfig(ProxyMode.SOCKS5, "[::1]", 1080), "socks5://[::1]:1080", "::1"),
            UriCase("direct", ProxyConfig(ProxyMode.DIRECT, "127.0.0.1", 7890), null, "127.0.0.1"),
            UriCase("invalid-scheme-host", ProxyConfig(ProxyMode.HTTP, "http://127.0.0.1", 7890), null, "http://127.0.0.1"),
            UriCase("invalid-embedded-port", ProxyConfig(ProxyMode.HTTP, "127.0.0.1:7890", 7890), null, "127.0.0.1:7890"),
            UriCase("invalid-empty-host", ProxyConfig(ProxyMode.HTTP, "", 7890), null, ""),
            UriCase("invalid-port", ProxyConfig(ProxyMode.HTTP, "127.0.0.1", 0), null, "127.0.0.1"),
        )
        cases.forEach { case ->
            assertEquals(case.name, case.expectedUri, case.config.toProxyUri())
            assertEquals(case.name, case.expectedSocketHost, case.config.socketHost())
            assertEquals(case.name, case.expectedUri, WebViewProxySupport.proxyRule(case.config))
        }
    }

    @Test
    fun `bypass normalization is shared by okhttp selector and domain helper`() {
        assertEquals("fe80::1", ProxyUri.normalizeBypassHost("[fe80::1%wlan0]"))
        assertTrue(ProxyUri.shouldBypassProxy("[fe80::1%wlan0]"))
        assertTrue(HttpClientFactory.shouldBypassProxy("[fe80::1%wlan0]"))
        assertTrue(ProxyUri.shouldBypassProxy("localhost"))
        assertTrue(ProxyUri.shouldBypassProxy("192.168.1.8"))
        assertFalse(ProxyUri.shouldBypassProxy("nyaa.si"))
        val patterns = ProxyUri.parseBypassPatterns("*.example.com, .corp.test\ndirect.host")
        assertEquals(listOf("*.example.com", ".corp.test", "direct.host"), patterns)
        assertTrue(ProxyUri.shouldBypassProxy("sub.example.com", customBypassPatterns = patterns))
        val webViewRules = ProxyUri.webViewBypassRules(customBypassList = "intranet.local")
        assertTrue(webViewRules.contains("localhost"))
        assertTrue(webViewRules.contains("127.0.0.1"))
        assertTrue(webViewRules.contains("intranet.local"))
        assertEquals("[2001:db8::1]", ProxyUri.bracketIpv6Host("2001:db8::1"))
        assertEquals("socks5", ProxyUri.scheme(ProxyMode.SOCKS5))
        assertNull(ProxyUri.scheme(ProxyMode.DIRECT))
    }
}
