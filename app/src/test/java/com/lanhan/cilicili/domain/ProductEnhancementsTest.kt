package com.lanhan.cilicili.domain

import com.lanhan.cilicili.domain.model.Bookmark
import com.lanhan.cilicili.domain.model.BookmarkImportMerger
import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SearchFacetFilter
import com.lanhan.cilicili.domain.model.SettingsBackupCodec
import com.lanhan.cilicili.domain.parser.IndexerCategoryParser
import com.lanhan.cilicili.domain.parser.MagnetNormalizer
import com.lanhan.cilicili.domain.parser.TitleMetadataParser
import com.lanhan.cilicili.domain.search.NsfwContentFilter
import com.lanhan.cilicili.domain.search.SearchOrchestrator
import com.lanhan.cilicili.domain.search.SearchResultProcessor
import com.lanhan.cilicili.domain.tracker.PublicTrackerList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductEnhancementsTest {

    @Test
    fun `title parser extracts resolution source codec subtitle and media type`() {
        val tags = TitleMetadataParser.parse("流浪地球 2160p BluRay HEVC 中文字幕")
        assertEquals("4K", tags.resolution)
        assertEquals("BluRay", tags.source)
        assertEquals("HEVC", tags.codec)
        assertEquals("中字", tags.subtitle)
        assertTrue(tags.badges.contains("4K"))
    }

    @Test
    fun `facet chips filter by resolution and chinese subtitles`() {
        val raw = listOf(
            raw("Show 1080p WEB-DL 中字", "h1"),
            raw("Show 720p HDTV", "h2"),
        )
        val processed = SearchResultProcessor.process(
            rawResults = raw,
            activeKeyword = "Show",
            facets = SearchFacetFilter(
                selectedResolutions = setOf("1080p"),
                chineseSubtitleOnly = true,
            ),
        )
        assertEquals(1, processed.displayed.size)
        assertEquals("h1", processed.displayed.first().infoHash)
    }

    @Test
    fun `hdr facet chip matches HDR HDR10 and DV while excluding non-HDR`() {
        val raw = listOf(
            raw("Movie 2160p HDR", "h1"),
            raw("Movie 2160p HDR10+", "h2"),
            raw("Movie 2160p Dolby Vision", "h3"),
            raw("Movie 2160p WEB-DL", "h4"),
        )
        val hdrFiltered = SearchResultProcessor.process(
            rawResults = raw,
            activeKeyword = "Movie",
            facets = SearchFacetFilter(selectedSources = setOf("HDR")),
        )
        assertEquals(setOf("h1", "h2", "h3"), hdrFiltered.displayed.map { it.infoHash }.toSet())

        val dvFiltered = SearchResultProcessor.process(
            rawResults = raw,
            activeKeyword = "Movie",
            facets = SearchFacetFilter(selectedSources = setOf("DV")),
        )
        assertEquals(listOf("h3"), dvFiltered.displayed.map { it.infoHash })
    }

    @Test
    fun `safe mode hides xxx categories and title heuristics while exclude terms still work`() {
        val raw = listOf(
            raw("Ubuntu 24.04 ISO", "aaa", categories = listOf("ISO")),
            raw("Some Title", "bbb", categories = listOf("6000")),
            raw("XXX sample pack", "ccc"),
            raw("Keep me CAM", "ddd"),
        )
        val safe = SearchResultProcessor.process(
            rawResults = raw,
            activeKeyword = "",
            nsfwSafeMode = true,
            facets = SearchFacetFilter(excludeQuery = "CAM"),
            strictRelevanceFilter = false,
        )
        assertEquals(listOf("aaa"), safe.displayed.map { it.infoHash })
        assertTrue(NsfwContentFilter.isNsfw("hello", listOf("6001")))
        assertFalse(NsfwContentFilter.isNsfw("Ubuntu", listOf("2000")))
    }

    @Test
    fun `prowlarr categories are preserved from json objects`() {
        val obj = Json.parseToJsonElement(
            """{"categories":[{"id":2000,"name":"Movies"},{"id":6000,"name":"XXX"}]}""",
        ).jsonObject
        val cats = IndexerCategoryParser.fromProwlarr(obj)
        assertTrue(cats.contains("Movies"))
        assertTrue(cats.contains("6000"))
    }

    @Test
    fun `bookmark json round trip merges by infoHash`() {
        val existing = listOf(
            Bookmark("aaa", "Old", "magnet:?xt=urn:btih:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"),
        )
        val json = SettingsBackupCodec.encodeBookmarksJson(
            listOf(
                Bookmark("aaa", "New Title", "magnet:?xt=urn:btih:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"),
                Bookmark("bbb", "Second", "magnet:?xt=urn:btih:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"),
            ),
        )
        val decoded = SettingsBackupCodec.decodeBookmarksJson(json).getOrThrow()
        val merged = BookmarkImportMerger.merge(existing, decoded)
        assertEquals(1, merged.imported)
        assertEquals(1, merged.updated)
        assertEquals(2, merged.bookmarks.size)
        assertEquals("New Title", merged.bookmarks.first { it.infoHash?.startsWith("aaa") == true }.title)
    }

    @Test
    fun `format magnet prefers custom trackers then remote then defaults`() {
        val magnet = "magnet:?xt=urn:btih:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val custom = MagnetNormalizer.formatMagnet(
            magnetUri = magnet,
            customTrackersRaw = "udp://custom.example:80/announce",
            publicTrackersRaw = "udp://remote.example:80/announce",
        )
        assertTrue(custom.contains("custom.example"))
        assertFalse(custom.contains("remote.example"))
        val remote = MagnetNormalizer.formatMagnet(
            magnetUri = magnet,
            publicTrackersRaw = "udp://remote.example:80/announce",
        )
        assertTrue(remote.contains("remote.example"))
        assertEquals(
            listOf("udp://remote.example:80/announce"),
            PublicTrackerList.parse("udp://remote.example:80/announce\n# comment"),
        )
    }

    @Test
    fun `aggregation copies categories and title tags`() {
        val aggregated = SearchOrchestrator.aggregateAndDeduplicate(
            listOf(raw("Movie 1080p WEB-DL", "abc", categories = listOf("Movies", "2000"))),
        )
        assertEquals("1080p", aggregated.first().titleTags.resolution)
        assertTrue(aggregated.first().categories.contains("Movies"))
    }

    private fun raw(
        title: String,
        hash: String,
        categories: List<String> = emptyList(),
    ) = RawSiteResult(
        siteId = 1L,
        siteName = "S",
        title = title,
        sizeText = "1 GB",
        sizeBytes = 1024L * 1024L * 1024L,
        dateText = "2026-01-01",
        detailUrl = "https://example.org/$hash",
        magnetUri = "magnet:?xt=urn:btih:$hash",
        infoHash = hash,
        categories = categories,
    )
}
