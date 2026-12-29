package com.lanhan.cilicili.domain.tracker

import com.lanhan.cilicili.domain.parser.MagnetNormalizer

/**
 * Parses a remote public tracker list (newline / whitespace separated announce URLs).
 */
object PublicTrackerList {
    const val DEFAULT_REMOTE_URL =
        "https://raw.githubusercontent.com/ngosang/trackerslist/master/trackers_best.txt"
    const val CDN_REMOTE_URL =
        "https://fastly.jsdelivr.net/gh/ngosang/trackerslist@master/trackers_best.txt"

    fun candidateUrls(primary: String = DEFAULT_REMOTE_URL): List<String> {
        val clean = primary.trim().ifBlank { DEFAULT_REMOTE_URL }
        return if (clean == DEFAULT_REMOTE_URL || clean == CDN_REMOTE_URL) {
            listOf(DEFAULT_REMOTE_URL, CDN_REMOTE_URL).distinct()
        } else {
            listOf(clean)
        }
    }

    fun parse(raw: String): List<String> = MagnetNormalizer.parseTrackerList(raw)

    fun effectivePublicTrackers(remoteRaw: String): List<String> {
        val remote = parse(remoteRaw)
        return remote.ifEmpty { MagnetNormalizer.DEFAULT_PUBLIC_TRACKERS }
    }
}
