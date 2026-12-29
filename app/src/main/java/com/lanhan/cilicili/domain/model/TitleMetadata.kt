package com.lanhan.cilicili.domain.model

/**
 * Normalized attributes extracted from a torrent title (and optional indexer categories).
 */
data class TitleMetadata(
    val resolution: String? = null,
    val source: String? = null,
    val hdr: String? = null,
    val codec: String? = null,
    val subtitle: String? = null,
    val mediaType: String? = null,
) {
    val badges: List<String>
        get() = listOfNotNull(resolution, source, hdr, codec, subtitle, mediaType)

    val isEmpty: Boolean
        get() = badges.isEmpty()
}

data class TorrentFileEntry(
    val name: String,
    val sizeText: String = "",
)
