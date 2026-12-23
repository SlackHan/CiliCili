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
    fun `proxy selector routes public hosts through HTTP or SOCKS5 proxy while bypassing LAN and Tailscale`() {
        val httpConfig = ProxyConfig(mode = ProxyMode.HTTP, host = "127.0.0.1", port = 7890)
        assertTrue(httpConfig.isActive)

        val selector = HttpClientFactory.buildBypassProxySelector(httpConfig)
        assertEquals(Proxy.Type.HTTP, selector.select(URI("https://nyaa.si/?q=test")).first().type())
        assertEquals(Proxy.Type.HTTP, selector.select(URI("https://raw.githubusercontent.com/test")).first().type())

        // Loopback, LAN, Tailscale CGNAT, and private suffixes stay direct
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://localhost:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://127.0.0.1:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://192.168.1.50:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://10.0.0.5:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://100.64.10.2:9696/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("https://nas.tailnet.ts.net/api")).first())
        assertEquals(Proxy.NO_PROXY, selector.select(URI("http://prowlarr.local/api")).first())

        val socksConfig = ProxyConfig(mode = ProxyMode.SOCKS5, host = "127.0.0.1", port = 10808)
        val socksSelector = HttpClientFactory.buildBypassProxySelector(socksConfig)
        assertEquals(Proxy.Type.SOCKS, socksSelector.select(URI("https://knaben.org/")).first().type())
    }

    @Test
    fun `inactive proxy config does not mark active`() {
        assertFalse(ProxyConfig(mode = ProxyMode.DIRECT, host = "127.0.0.1", port = 7890).isActive)
        assertFalse(ProxyConfig(mode = ProxyMode.HTTP, host = "", port = 7890).isActive)
        assertFalse(ProxyConfig(mode = ProxyMode.HTTP, host = "127.0.0.1", port = 0).isActive)
    }
}
