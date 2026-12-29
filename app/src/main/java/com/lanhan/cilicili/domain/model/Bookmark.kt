package com.lanhan.cilicili.domain.model

/**
 * Pure domain model representing a locally bookmarked torrent item.
 */
data class Bookmark(
    val dedupKey: String,
    val title: String,
    val magnetUri: String? = null,
    val infoHash: String? = null,
    val sizeText: String = "",
    val sizeBytes: Long = -1L,
    val dateText: String = "",
    val seeders: Int? = null,
    val primarySiteId: Long = 0L,
    val primarySiteName: String = "",
    val detailUrl: String? = null,
    val sourceNames: List<String> = emptyList(),
    val addedAt: Long = System.currentTimeMillis(),
) {
    val displaySiteLabel: String
        get() = when {
            sourceNames.size > 1 -> "${sourceNames.first()} +${sourceNames.size - 1}"
            sourceNames.size == 1 -> sourceNames.first()
            else -> primarySiteName
        }

    fun toAggregatedMagnetItem(): AggregatedMagnetItem {
        val sources = if (sourceNames.isEmpty()) {
            listOf(
                SiteSourceRef(
                    siteId = primarySiteId,
                    siteName = primarySiteName,
                    detailUrl = detailUrl.orEmpty(),
                    magnetUri = magnetUri,
                ),
            )
        } else {
            sourceNames.mapIndexed { index, siteName ->
                SiteSourceRef(
                    siteId = if (index == 0) primarySiteId else 0L,
                    siteName = siteName,
                    detailUrl = if (index == 0) detailUrl.orEmpty() else "",
                    magnetUri = if (index == 0) magnetUri else null,
                )
            }
        }
        return AggregatedMagnetItem(
            dedupKey = dedupKey,
            infoHash = infoHash,
            title = title,
            sizeText = sizeText,
            sizeBytes = sizeBytes,
            dateText = dateText,
            magnetUri = magnetUri,
            sources = sources,
            seeders = seeders,
            titleTags = com.lanhan.cilicili.domain.parser.TitleMetadataParser.parse(title),
        )
    }
}

fun AggregatedMagnetItem.toBookmark(
    addedAt: Long = System.currentTimeMillis(),
): Bookmark {
    val primary = sources.firstOrNull()
    val names = sources
        .map { it.siteName.trim() }
        .filter { it.isNotBlank() }
        .distinct()
    return Bookmark(
        dedupKey = dedupKey,
        title = title,
        magnetUri = magnetUri,
        infoHash = infoHash,
        sizeText = sizeText,
        sizeBytes = sizeBytes,
        dateText = dateText,
        seeders = seeders,
        primarySiteId = primary?.siteId ?: 0L,
        primarySiteName = primary?.siteName.orEmpty(),
        detailUrl = primary?.detailUrl?.takeIf { it.isNotBlank() },
        sourceNames = if (names.isNotEmpty()) names else listOfNotNull(primary?.siteName?.takeIf { it.isNotBlank() }),
        addedAt = addedAt,
    )
}
