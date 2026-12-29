package com.lanhan.cilicili.domain

import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.ProxyMode
import com.lanhan.cilicili.domain.parser.TitleMetadataParser
import com.lanhan.cilicili.domain.search.NsfwContentFilter
import com.lanhan.cilicili.ui.components.WebViewProxySupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewRegressionTest {

    @Test
    fun `title parser does not treat size or english words as chinese subtitle tags`() {
        assertNull(TitleMetadataParser.parse("Ubuntu 8GB ISO").subtitle)
        assertNull(TitleMetadataParser.parse("Movie 16GB").subtitle)
        assertNull(TitleMetadataParser.parse("RGB lighting pack").subtitle)
        assertNull(TitleMetadataParser.parse("Watchtower S01").subtitle)
        assertNull(TitleMetadataParser.parse("Epochs documentary").subtitle)
        assertEquals("简中", TitleMetadataParser.parse("Show CHS").subtitle)
        assertEquals("繁中", TitleMetadataParser.parse("Show CHT").subtitle)
    }

    @Test
    fun `title parser detects dotted H264 and H265 codecs`() {
        assertEquals("HEVC", TitleMetadataParser.parse("Film 1080p H.265").codec)
        assertEquals("H.264", TitleMetadataParser.parse("Film 1080p H.264").codec)
    }

    @Test
    fun `nsfw filter ignores young adult and matches cjk adjacent av tokens`() {
        assertFalse(NsfwContentFilter.isNsfwCategory("Books/Young Adult"))
        assertTrue(NsfwContentFilter.isNsfwCategory("XXX"))
        assertTrue(NsfwContentFilter.isNsfw("日本AV女优合集", emptyList()))
        assertFalse(NsfwContentFilter.isNsfw("Young Adult novel", listOf("Books/Young Adult")))
        assertTrue(
            NsfwContentFilter.isNsfw(
                title = "plain title",
                categories = emptyList(),
                titleTags = com.lanhan.cilicili.domain.model.TitleMetadata(mediaType = "成人"),
            ),
        )
        assertFalse(NsfwContentFilter.isNsfw("plain title", emptyList()))
    }

    @Test
    fun `webview proxy rule uses socks5 and brackets ipv6 hosts`() {
        val socks = ProxyConfig(mode = ProxyMode.SOCKS5, host = "127.0.0.1", port = 7890)
        assertEquals("socks5://127.0.0.1:7890", WebViewProxySupport.proxyRule(socks))
        val ipv6 = ProxyConfig(mode = ProxyMode.HTTP, host = "2001:db8::1", port = 8080)
        assertEquals("http://[2001:db8::1]:8080", WebViewProxySupport.proxyRule(ipv6))
        assertEquals("[2001:db8::1]", WebViewProxySupport.bracketIpv6Host("2001:db8::1"))
    }
}
