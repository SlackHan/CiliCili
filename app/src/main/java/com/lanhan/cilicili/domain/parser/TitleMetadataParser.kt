package com.lanhan.cilicili.domain.parser

import com.lanhan.cilicili.domain.model.TitleMetadata
import com.lanhan.cilicili.domain.model.TitleTag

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

    private fun firstMatch(text: String, patterns: List<Pair<Regex, TitleTag>>): String? {
        for ((regex, tag) in patterns) {
            if (regex.containsMatchIn(text)) return tag.label
        }
        return null
    }

    private val RESOLUTION_PATTERNS = listOf(
        Regex("\\b(4320p|8k)\\b", RegexOption.IGNORE_CASE) to TitleTag.RES_8K,
        Regex("\\b(2160p|4k|uhd)\\b", RegexOption.IGNORE_CASE) to TitleTag.RES_4K,
        Regex("\\b1080p\\b", RegexOption.IGNORE_CASE) to TitleTag.RES_1080P,
        Regex("\\b720p\\b", RegexOption.IGNORE_CASE) to TitleTag.RES_720P,
        Regex("\\b480p\\b", RegexOption.IGNORE_CASE) to TitleTag.RES_480P,
    )

    private val SOURCE_PATTERNS = listOf(
        Regex("\\b(blu-?ray|bdrip|bdremux|remux)\\b", RegexOption.IGNORE_CASE) to TitleTag.SRC_BLURAY,
        Regex("\\bweb-?dl\\b", RegexOption.IGNORE_CASE) to TitleTag.SRC_WEBDL,
        Regex("\\bweb-?rip\\b", RegexOption.IGNORE_CASE) to TitleTag.SRC_WEBRIP,
        Regex("\\b(hdtv|hdrip)\\b", RegexOption.IGNORE_CASE) to TitleTag.SRC_HDTV,
        Regex("\\bdvdrip\\b", RegexOption.IGNORE_CASE) to TitleTag.SRC_DVDRIP,
    )

    private val HDR_PATTERNS = listOf(
        Regex("\\b(dolby[ .]?vision|dovi|dv)\\b", RegexOption.IGNORE_CASE) to TitleTag.DV,
        Regex("\\bhdr10\\+?\\b", RegexOption.IGNORE_CASE) to TitleTag.HDR10,
        Regex("\\bhdr\\b", RegexOption.IGNORE_CASE) to TitleTag.HDR,
    )

    private val CODEC_PATTERNS = listOf(
        Regex("\\b(av1)\\b", RegexOption.IGNORE_CASE) to TitleTag.CODEC_AV1,
        Regex("\\b(x265|h[ .]?265|hevc)\\b", RegexOption.IGNORE_CASE) to TitleTag.CODEC_HEVC,
        Regex("\\b(x264|h[ .]?264|avc)\\b", RegexOption.IGNORE_CASE) to TitleTag.CODEC_H264,
        Regex("\\b(xvid|divx)\\b", RegexOption.IGNORE_CASE) to TitleTag.CODEC_XVID,
        Regex("\\b(flac)\\b", RegexOption.IGNORE_CASE) to TitleTag.CODEC_FLAC,
        Regex("\\b(aac)\\b", RegexOption.IGNORE_CASE) to TitleTag.CODEC_AAC,
    )

    private val SUBTITLE_PATTERNS = listOf(
        Regex("中英双语|双语字幕|简繁中字|简繁英") to TitleTag.SUB_BILINGUAL,
        Regex("简体中字|简中|\\bchs\\b|\\bgb\\b", RegexOption.IGNORE_CASE) to TitleTag.SUB_CHS,
        Regex("繁体中字|繁中|\\bcht\\b|\\bbig5\\b", RegexOption.IGNORE_CASE) to TitleTag.SUB_CHT,
        Regex("中文字幕|中字|chinese\\s*sub", RegexOption.IGNORE_CASE) to TitleTag.SUB_ZH,
        Regex("\\b(eng[- ]?sub|english\\s*sub)\\b", RegexOption.IGNORE_CASE) to TitleTag.SUB_EN,
    )

    private val MEDIA_TYPE_PATTERNS = listOf(
        Regex("\\b(complete\\s*series|season\\s*\\d+|s\\d{1,2}e\\d{1,2}|tv)\\b", RegexOption.IGNORE_CASE) to TitleTag.MEDIA_SERIES,
        Regex("\\b(anime|ova|ona)\\b", RegexOption.IGNORE_CASE) to TitleTag.MEDIA_ANIME,
        Regex("\\b(flac|mp3|ape|wav|ost|album)\\b", RegexOption.IGNORE_CASE) to TitleTag.MEDIA_AUDIO,
        Regex("\\b(iso|img)\\b", RegexOption.IGNORE_CASE) to TitleTag.MEDIA_IMAGE,
        Regex("\\b(epub|pdf|mobi|azw3)\\b", RegexOption.IGNORE_CASE) to TitleTag.MEDIA_DOC,
        Regex("\\b(xxx|porn)\\b", RegexOption.IGNORE_CASE) to TitleTag.MEDIA_ADULT,
        Regex("\\b(movie|film)\\b", RegexOption.IGNORE_CASE) to TitleTag.MEDIA_MOVIE,
    )
}
