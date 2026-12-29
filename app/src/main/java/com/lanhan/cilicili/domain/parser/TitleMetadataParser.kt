package com.lanhan.cilicili.domain.parser

import com.lanhan.cilicili.domain.model.TitleMetadata

/**
 * Pure-Kotlin extractor for structured torrent-title tags.
 * Matches common scene / Chinese release tokens without depending on Android APIs.
 */
object TitleMetadataParser {

    fun parse(title: String): TitleMetadata {
        if (title.isBlank()) return TitleMetadata()
        val haystack = title.replace('_', ' ')
        return TitleMetadata(
            resolution = firstMatch(haystack, RESOLUTION_PATTERNS),
            source = firstMatch(haystack, SOURCE_PATTERNS),
            hdr = firstMatch(haystack, HDR_PATTERNS),
            codec = firstMatch(title, CODEC_PATTERNS) ?: firstMatch(haystack, CODEC_PATTERNS),
            subtitle = firstMatch(title, SUBTITLE_PATTERNS) ?: firstMatch(haystack, SUBTITLE_PATTERNS),
            mediaType = firstMatch(haystack, MEDIA_TYPE_PATTERNS),
        )
    }

    private fun firstMatch(text: String, patterns: List<Pair<Regex, String>>): String? {
        for ((regex, label) in patterns) {
            if (regex.containsMatchIn(text)) return label
        }
        return null
    }

    private val RESOLUTION_PATTERNS = listOf(
        Regex("\\b(4320p|8k)\\b", RegexOption.IGNORE_CASE) to "8K",
        Regex("\\b(2160p|4k|uhd)\\b", RegexOption.IGNORE_CASE) to "4K",
        Regex("\\b1080p\\b", RegexOption.IGNORE_CASE) to "1080p",
        Regex("\\b720p\\b", RegexOption.IGNORE_CASE) to "720p",
        Regex("\\b480p\\b", RegexOption.IGNORE_CASE) to "480p",
    )

    private val SOURCE_PATTERNS = listOf(
        Regex("\\b(blu-?ray|bdrip|bdremux|remux)\\b", RegexOption.IGNORE_CASE) to "BluRay",
        Regex("\\bweb-?dl\\b", RegexOption.IGNORE_CASE) to "WEB-DL",
        Regex("\\bweb-?rip\\b", RegexOption.IGNORE_CASE) to "WEBRip",
        Regex("\\b(hdtv|hdrip)\\b", RegexOption.IGNORE_CASE) to "HDTV",
        Regex("\\bdvdrip\\b", RegexOption.IGNORE_CASE) to "DVDRip",
    )

    private val HDR_PATTERNS = listOf(
        Regex("\\b(dolby[ .]?vision|dovi|dv)\\b", RegexOption.IGNORE_CASE) to "DV",
        Regex("\\bhdr10\\+?\\b", RegexOption.IGNORE_CASE) to "HDR10",
        Regex("\\bhdr\\b", RegexOption.IGNORE_CASE) to "HDR",
    )

    private val CODEC_PATTERNS = listOf(
        Regex("\\b(av1)\\b", RegexOption.IGNORE_CASE) to "AV1",
        Regex("\\b(x265|h[ .]?265|hevc)\\b", RegexOption.IGNORE_CASE) to "HEVC",
        Regex("\\b(x264|h[ .]?264|avc)\\b", RegexOption.IGNORE_CASE) to "H.264",
        Regex("\\b(xvid|divx)\\b", RegexOption.IGNORE_CASE) to "XviD",
        Regex("\\b(flac)\\b", RegexOption.IGNORE_CASE) to "FLAC",
        Regex("\\b(aac)\\b", RegexOption.IGNORE_CASE) to "AAC",
    )

    private val SUBTITLE_PATTERNS = listOf(
        Regex("中英双语|双语字幕|简繁中字|简繁英") to "双语",
        Regex("简体中字|简中|\\bchs\\b|\\bgb\\b", RegexOption.IGNORE_CASE) to "简中",
        Regex("繁体中字|繁中|\\bcht\\b|\\bbig5\\b", RegexOption.IGNORE_CASE) to "繁中",
        Regex("中文字幕|中字|chinese\\s*sub", RegexOption.IGNORE_CASE) to "中字",
        Regex("\\b(eng[- ]?sub|english\\s*sub)\\b", RegexOption.IGNORE_CASE) to "英字",
    )

    private val MEDIA_TYPE_PATTERNS = listOf(
        Regex("\\b(complete\\s*series|season\\s*\\d+|s\\d{1,2}e\\d{1,2}|tv)\\b", RegexOption.IGNORE_CASE) to "剧集",
        Regex("\\b(anime|ova|ona)\\b", RegexOption.IGNORE_CASE) to "动画",
        Regex("\\b(flac|mp3|ape|wav|ost|album)\\b", RegexOption.IGNORE_CASE) to "音频",
        Regex("\\b(iso|img)\\b", RegexOption.IGNORE_CASE) to "镜像",
        Regex("\\b(epub|pdf|mobi|azw3)\\b", RegexOption.IGNORE_CASE) to "文档",
        Regex("\\b(xxx|porn)\\b", RegexOption.IGNORE_CASE) to "成人",
        Regex("\\b(movie|film)\\b", RegexOption.IGNORE_CASE) to "电影",
    )
}
