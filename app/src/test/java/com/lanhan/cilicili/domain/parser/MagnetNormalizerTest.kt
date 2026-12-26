package com.lanhan.cilicili.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MagnetNormalizerTest {

    @Test
    fun `normalizes uppercase hex magnet preserving original uri`() {
        val raw = "magnet:?xt=urn:btih:ABCDEF0123456789ABCDEF0123456789ABCDEF01&dn=Ubuntu"
        val res = MagnetNormalizer.normalize(raw)
        assertNotNull(res)
        assertEquals("abcdef0123456789abcdef0123456789abcdef01", res!!.infoHash)
        assertEquals(raw, res.magnetUri)
    }

    @Test
    fun `converts base32 btih to lowercase 40-char hex`() {
        // 32-char Base32 of 20 bytes (0xda, 0x39, ...)
        val raw = "magnet:?xt=urn:btih:3I42H3S6NNFQ2MSVX7XZKYAYSCX5QBYJ"
        val res = MagnetNormalizer.normalize(raw)
        assertNotNull(res)
        assertEquals(40, res!!.infoHash.length)
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", res.infoHash)
    }

    @Test
    fun `builds magnet uri from slash hash path`() {
        val path = "/hash/0123456789abcdef0123456789abcdef01234567.html"
        val res = MagnetNormalizer.normalize(path, "Ubuntu 24.04 LTS")
        assertNotNull(res)
        assertEquals("0123456789abcdef0123456789abcdef01234567", res!!.infoHash)
        assertTrue(res.magnetUri.startsWith("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567"))
        assertTrue(res.magnetUri.contains("&dn=Ubuntu%2024.04%20LTS"))
    }

    @Test
    fun `returns null when no hash or magnet is present`() {
        assertNull(MagnetNormalizer.normalize("/detail/12345.html", "Test"))
        assertNull(MagnetNormalizer.normalize("   "))
        assertNull(MagnetNormalizer.normalize(null))
    }

    @Test
    fun `appendTrackers adds missing trackers, normalizes trailing slashes and pluses, and preserves fragments`() {
        val existingTracker = "udp://tracker.opentrackr.org:1337/announce/"
        val plusTracker = "https://tracker.example.org/announce+v2"
        val extraTracker = "udp://open.stealth.si:80/announce"
        val base = "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567" +
            "&tr=udp%3A%2F%2Ftracker.opentrackr.org%3A1337%2Fannounce" +
            "&tr=https%3A%2F%2Ftracker.example.org%2Fannounce+v2#section1"

        val enhanced = MagnetNormalizer.appendTrackers(base, listOf(existingTracker, plusTracker, extraTracker))
        // Both existingTracker (trailing slash variant) and plusTracker (literal '+') must be deduplicated
        val beforeFragment = enhanced.substringBefore('#')
        val trCount = beforeFragment.split("&tr=").size - 1
        assertEquals(3, trCount)
        assertTrue(beforeFragment.contains("open.stealth.si"))
        assertTrue(enhanced.endsWith("#section1"))

        // Non-magnet URI is returned unchanged
        assertEquals("https://example.org", MagnetNormalizer.appendTrackers("https://example.org"))
    }

    @Test
    fun `parseTrackerList, stripDisplayName, and formatMagnet apply user magnet preferences`() {
        val parsed = MagnetNormalizer.parseTrackerList(
            "udp://a.example:1337/announce\nhttp://b.example/ann, invalid://skip\nUDP://a.example:1337/announce/",
        )
        assertEquals(listOf("udp://a.example:1337/announce", "http://b.example/ann"), parsed)

        val base = "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567&dn=Sample%20File"
        val stripped = MagnetNormalizer.stripDisplayName(base)
        assertEquals("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567", stripped)

        val formatted = MagnetNormalizer.formatMagnet(
            magnetUri = base,
            includeDisplayName = false,
            appendTrackers = true,
            customTrackersRaw = "udp://custom.example:6969/announce",
        )
        assertTrue(!formatted.contains("&dn="))
        assertTrue(formatted.contains("custom.example"))
    }
}
