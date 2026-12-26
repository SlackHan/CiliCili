package com.lanhan.cilicili.data.network

import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.ProxyMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Proxy
import java.net.URI

class HttpClientFactoryTest {

    @Test
    fun `proxy selector routes public hosts through HTTP or SOCKS5 proxy while bypassing LAN, IPv6, and single-label hosts`() {
        val httpConfig = ProxyConfig(mode = ProxyMode.HTTP, host = "127.0.0.1", port = 7890)
        assertTrue(httpConfig.isActive)

        val selector = HttpClientFactory.buildBypassProxySelector(httpConfig)
        // Public hosts route through proxy
        assertEquals(Proxy.Type.HTTP, selector.select(URI("https://nyaa.si/?q=test")).first().type())
        assertEquals(Proxy.Type.HTTP, selector.select(URI("https://raw.githubusercontent.com/test")).first().type())
        assertEquals(Proxy.Type.HTTP, selector.select(URI("https://[2606:4700:4700::1111]/dns")).first().type())
        assertEquals(Proxy.Type.HTTP, selector.select(URI("http://[::ffff:8.8.8.8]/test")).first().type())

        // IPv4 loopback, LAN, link-local, Tailscale CGNAT stay direct
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://localhost:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://127.0.0.1:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://192.168.1.50:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://10.0.0.5:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://172.20.1.2:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://169.254.10.20/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://100.64.10.2:9696/api")).first())

        // Private suffixes & single-label intranet hostnames stay direct
        assertEquals(Proxy.NO_PROXY, selector.select(URI("https://nas.tailnet.ts.net/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://prowlarr.local/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://prowlarr:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://nas:8080/api")).first())

        // IPv6 loopback, ULA (fc00::/7), link-local (fe80::/10), and private IPv4-mapped IPv6 stay direct
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://[::1]:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://[fd12:3456:789a::1]:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://[fc00::1]:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://[fe80::1]:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://[::ffff:192.168.1.5]:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://[::ffff:100.64.0.1]:9696/api")).first())

        // Direct unit check for zone-ID suffixed link-local IPv6
        assertTrue(HttpClientFactory.shouldBypassProxy("[fe80::1%wlan0]"))

        val socksConfig = ProxyConfig(mode = ProxyMode.SOCKS5, host = "127.0.0.1", port = 10808)
        val socksSelector = HttpClientFactory.buildBypassProxySelector(socksConfig)
        assertEquals(Proxy.Type.SOCKS, socksSelector.select(URI("https://knaben.org/")).first().type())
    }

    @Test
    fun `ProxyConfig validates host formats and rejects schemes or embedded ports`() {
        assertTrue(ProxyConfig.isValidHost("127.0.0.1"))
        assertTrue(ProxyConfig.isValidHost("proxy.example.com"))
        assertTrue(ProxyConfig.isValidHost("clash"))
        assertTrue(ProxyConfig.isValidHost("::1"))
        assertTrue(ProxyConfig.isValidHost("[::1]"))

        assertFalse(ProxyConfig.isValidHost(""))
        assertFalse(ProxyConfig.isValidHost("http://127.0.0.1"))
        assertFalse(ProxyConfig.isValidHost("127.0.0.1:7890"))
        assertFalse(ProxyConfig.isValidHost("127.0.0.1/path"))
        assertFalse(ProxyConfig.isValidHost("bad host"))

        assertFalse(ProxyConfig(mode = ProxyMode.DIRECT, host = "127.0.0.1", port = 7890).isActive)
        assertFalse(ProxyConfig(mode = ProxyMode.HTTP, host = "http://127.0.0.1", port = 7890).isActive)
        assertFalse(ProxyConfig(mode = ProxyMode.HTTP, host = "127.0.0.1:7890", port = 7890).isActive)
        assertFalse(ProxyConfig(mode = ProxyMode.HTTP, host = "127.0.0.1", port = 0).isActive)
    }

    @Test
    fun `supports custom bypass patterns, private bypass toggle, HTTP proxy auth, and custom DoH validation`() {
        val config = ProxyConfig(mode = ProxyMode.HTTP, host = "127.0.0.1", port = 7890, username = "u", password = "p")
        assertTrue(config.hasAuth)

        val customSelector = HttpClientFactory.buildBypassProxySelector(
            proxyConfig = config,
            bypassPrivateNetworks = false,
            customBypassList = "*.example.com, .corp.test, direct.host",
        )
        assertEquals(Proxy.NO_PROXY, customSelector.select(URI("https://sub.example.com/")).first())
        assertEquals(Proxy.NO_PROXY, customSelector.select(URI("https://example.com/")).first())
        assertEquals(Proxy.NO_PROXY, customSelector.select(URI("https://api.corp.test/")).first())
        assertEquals(Proxy.NO_PROXY, customSelector.select(URI("https://direct.host/")).first())
        // With private bypass disabled, LAN routes through proxy
        assertEquals(Proxy.Type.HTTP, customSelector.select(URI("http://192.168.1.50:9696/")).first().type())

        val auth = HttpClientFactory.buildHttpProxyAuthenticator("alice", "pw")
        val initialReq = okhttp3.Request.Builder().url("https://example.org/").build()
        val challengeResp = okhttp3.Response.Builder()
            .request(initialReq)
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(407)
            .message("Proxy Auth Required")
            .build()
        val retried = auth.authenticate(null, challengeResp)
        assertTrue(retried?.header("Proxy-Authorization")?.startsWith("Basic ") == true)
        val loopResp = challengeResp.newBuilder().request(retried!!).build()
        assertEquals(null, auth.authenticate(null, loopResp))

        assertTrue(com.lanhan.cilicili.domain.model.DohProvider.isValidCustomUrl("https://dns.adguard-dns.com/dns-query"))
        assertFalse(com.lanhan.cilicili.domain.model.DohProvider.isValidCustomUrl("http://dns.adguard-dns.com/dns-query"))
        assertFalse(com.lanhan.cilicili.domain.model.DohProvider.isValidCustomUrl("not-a-url"))
    }
}
