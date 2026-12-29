package com.lanhan.cilicili.domain.parser

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class NormalizedMagnet(
    val infoHash: String,
    val magnetUri: String,
)

/**
 * Extracts and normalizes BitTorrent InfoHash (SHA-1 40-char hex or Base32) and magnet URIs
 * from raw links, `/hash/<hex>` paths, or arbitrary detail-page HTML fragments.
 */
object MagnetNormalizer {

    private val MAGNET_URI_REGEX = Regex("(?i)magnet:\\?xt=urn:btih:[a-z0-9]{32,40}[^\\s\"'<>]*")
    private val BTIH_HEX_REGEX = Regex("(?i)urn:btih:([a-f0-9]{40})(?![a-f0-9])")
    private val BTIH_BASE32_REGEX = Regex("(?i)urn:btih:([a-z2-7]{32})(?![a-z0-9])")
    private val STANDALONE_HEX40_REGEX = Regex("(?i)(?<![a-f0-9])([a-f0-9]{40})(?![a-f0-9])")

    /**
     * Normalizes a candidate string (magnet URI, `/hash/<hex>`, or page URL) into a
     * canonical lowercase 40-char hex [infoHash] and playable [magnetUri].
     */
    fun normalize(raw: String?, title: String? = null): NormalizedMagnet? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null

        val matchedMagnet = MAGNET_URI_REGEX.find(trimmed)?.value
        val candidate = matchedMagnet ?: trimmed

        val hexHash = extractHexInfoHash(candidate) ?: return null
        val magnetUri = if (candidate.startsWith("magnet:?", ignoreCase = true)) {
            candidate
        } else {
            buildMagnetUri(hexHash, title)
        }
        return NormalizedMagnet(infoHash = hexHash, magnetUri = magnetUri)
    }

    /**
     * Extracts a lowercase 40-character hex InfoHash from [input], converting Base32 if needed.
     */
    fun extractHexInfoHash(input: String): String? {
        BTIH_HEX_REGEX.find(input)?.groupValues?.getOrNull(1)?.let {
            return it.lowercase()
        }
        BTIH_BASE32_REGEX.find(input)?.groupValues?.getOrNull(1)?.let { base32 ->
            decodeBase32ToHex(base32)?.let { return it }
        }
        STANDALONE_HEX40_REGEX.find(input)?.groupValues?.getOrNull(1)?.let {
            return it.lowercase()
        }
        return null
    }

    /**
     * Builds a standard `magnet:?xt=urn:btih:...` URI with an optional URL-encoded display name.
     */
    fun buildMagnetUri(hexInfoHash: String, title: String? = null): String {
        val cleanHash = hexInfoHash.trim().lowercase()
        val encodedName = title
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { "&dn=${URLEncoder.encode(it, StandardCharsets.UTF_8.name()).replace("+", "%20")}" }
            .orEmpty()
        return "magnet:?xt=urn:btih:$cleanHash$encodedName"
    }

    /**
     * Appends public BitTorrent trackers (`&tr=...`) to a magnet URI when not already present,
     * improving peer discovery for bare InfoHash magnets returned by public APIs.
     */
    fun appendTrackers(
        magnetUri: String,
        trackers: List<String> = DEFAULT_PUBLIC_TRACKERS,
    ): String {
        val trimmed = magnetUri.trim()
        if (!trimmed.startsWith("magnet:?", ignoreCase = true) || trackers.isEmpty()) {
            return magnetUri
        }
        val hashIdx = trimmed.indexOf('#')
        val basePart = if (hashIdx >= 0) trimmed.substring(0, hashIdx) else trimmed
        val fragmentPart = if (hashIdx >= 0) trimmed.substring(hashIdx) else ""

        val existingTrackers = LinkedHashSet<String>()
        val query = basePart.substringAfter('?', "")
        for (part in query.split('&')) {
            if (part.startsWith("tr=", ignoreCase = true)) {
                val normalized = normalizeTrackerForDedup(part.substring(3))
                if (normalized.isNotEmpty()) existingTrackers.add(normalized)
            }
        }
        val sb = StringBuilder(basePart)
        for (tracker in trackers) {
            val clean = tracker.trim()
            if (clean.isEmpty()) continue
            val normalized = normalizeTrackerForDedup(clean)
            if (normalized.isNotEmpty() && existingTrackers.add(normalized)) {
                sb.append("&tr=")
                sb.append(URLEncoder.encode(clean, StandardCharsets.UTF_8.name()).replace("+", "%20"))
            }
        }
        sb.append(fragmentPart)
        return sb.toString()
    }

    private fun normalizeTrackerForDedup(raw: String): String =
        percentDecodeLiteralPlus(raw).trim().lowercase().trimEnd('/')

    private fun percentDecodeLiteralPlus(input: String): String {
        if (!input.contains('%')) return input
        val out = java.io.ByteArrayOutputStream(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch == '%' && i + 2 < input.length) {
                val hi = Character.digit(input[i + 1], 16)
                val lo = Character.digit(input[i + 2], 16)
                if (hi >= 0 && lo >= 0) {
                    out.write((hi shl 4) or lo)
                    i += 3
                    continue
                }
            }
            val utf8 = ch.toString().toByteArray(StandardCharsets.UTF_8)
            out.write(utf8)
            i += 1
        }
        return out.toString(StandardCharsets.UTF_8.name())
    }

    /**
     * Parses user-entered tracker URLs separated by newlines, commas, or whitespace, keeping
     * valid `udp://`, `http://`, `https://`, or `wss://` entries deduplicated in order.
     */
    fun parseTrackerList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (part in raw.split(TRACKER_SPLIT_REGEX)) {
            val clean = part.trim()
            if (clean.isEmpty()) continue
            val lower = clean.lowercase()
            val validScheme = lower.startsWith("udp://") ||
                lower.startsWith("http://") ||
                lower.startsWith("https://") ||
                lower.startsWith("wss://")
            if (!validScheme) continue
            val key = lower.trimEnd('/')
            if (seen.add(key)) {
                result.add(clean)
            }
        }
        return result
    }

    /**
     * Removes any `&dn=...` display-name query parameter from a magnet URI.
     */
    fun stripDisplayName(magnetUri: String): String {
        val trimmed = magnetUri.trim()
        if (!trimmed.startsWith("magnet:?", ignoreCase = true)) return magnetUri
        val hashIdx = trimmed.indexOf('#')
        val basePart = if (hashIdx >= 0) trimmed.substring(0, hashIdx) else trimmed
        val fragmentPart = if (hashIdx >= 0) trimmed.substring(hashIdx) else ""
        val query = basePart.substringAfter('?', "")
        val kept = query.split('&').filterNot { it.startsWith("dn=", ignoreCase = true) }
        return "magnet:?${kept.joinToString("&")}$fragmentPart"
    }

    /**
     * Applies user magnet formatting preferences (optional `&dn=` removal and tracker injection).
     */
    fun formatMagnet(
        magnetUri: String,
        includeDisplayName: Boolean = true,
        appendTrackers: Boolean = true,
        customTrackersRaw: String = "",
        publicTrackersRaw: String = "",
    ): String {
        var result = if (includeDisplayName) magnetUri else stripDisplayName(magnetUri)
        if (appendTrackers) {
            val custom = parseTrackerList(customTrackersRaw)
            val remote = parseTrackerList(publicTrackersRaw)
            val trackers = when {
                custom.isNotEmpty() -> custom
                remote.isNotEmpty() -> remote
                else -> DEFAULT_PUBLIC_TRACKERS
            }
            result = appendTrackers(result, trackers)
        }
        return result
    }

    private val TRACKER_SPLIT_REGEX = Regex("[\\r\\n,\\s]+")

    val DEFAULT_PUBLIC_TRACKERS: List<String> = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://exodus.desync.com:6969/announce",
        "udp://open.demonii.com:1337/announce",
        "https://tracker.tamersunion.org:443/announce",
    )

    private fun decodeBase32ToHex(input: String): String? {
        val clean = input.trim().uppercase()
        if (clean.length != 32) return null
        val out = ByteArray(20)
        var buffer = 0
        var bitsLeft = 0
        var outIndex = 0
        for (ch in clean) {
            val value = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in '2'..'7' -> ch - '2' + 26
                else -> return null
            }
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                if (outIndex >= out.size) return null
                out[outIndex++] = ((buffer shr bitsLeft) and 0xFF).toByte()
            }
        }
        if (outIndex != out.size) return null
        return out.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }
}
