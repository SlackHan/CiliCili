package com.lanhan.cilicili.domain.model

enum class TitleTagGroup {
    RESOLUTION,
    SOURCE,
    HDR,
    CODEC,
    SUBTITLE,
    MEDIA_TYPE,
}

/**
 * How a parsed [TitleTag] participates in search facet chips.
 * Adding a new [TitleTag] without a [facetMembership] branch fails compilation.
 */
sealed class TitleFacetMembership {
    data class Resolution(val chip: String) : TitleFacetMembership()
    data class Source(val chip: String) : TitleFacetMembership()
    data class Hdr(val umbrellaChip: String, val exactChip: String) : TitleFacetMembership()
    data class Subtitle(val chineseChip: Boolean) : TitleFacetMembership()
    data class MediaType(val chip: String) : TitleFacetMembership()
    data object DisplayOnly : TitleFacetMembership()
}

enum class TitleTag(
    val label: String,
    val group: TitleTagGroup,
) {
    RES_8K("8K", TitleTagGroup.RESOLUTION),
    RES_4K("4K", TitleTagGroup.RESOLUTION),
    RES_1080P("1080p", TitleTagGroup.RESOLUTION),
    RES_720P("720p", TitleTagGroup.RESOLUTION),
    RES_480P("480p", TitleTagGroup.RESOLUTION),

    SRC_BLURAY("BluRay", TitleTagGroup.SOURCE),
    SRC_WEBDL("WEB-DL", TitleTagGroup.SOURCE),
    SRC_WEBRIP("WEBRip", TitleTagGroup.SOURCE),
    SRC_HDTV("HDTV", TitleTagGroup.SOURCE),
    SRC_DVDRIP("DVDRip", TitleTagGroup.SOURCE),

    HDR("HDR", TitleTagGroup.HDR),
    HDR10("HDR10", TitleTagGroup.HDR),
    DV("DV", TitleTagGroup.HDR),

    CODEC_AV1("AV1", TitleTagGroup.CODEC),
    CODEC_HEVC("HEVC", TitleTagGroup.CODEC),
    CODEC_H264("H.264", TitleTagGroup.CODEC),
    CODEC_XVID("XviD", TitleTagGroup.CODEC),
    CODEC_FLAC("FLAC", TitleTagGroup.CODEC),
    CODEC_AAC("AAC", TitleTagGroup.CODEC),

    SUB_BILINGUAL("双语", TitleTagGroup.SUBTITLE),
    SUB_CHS("简中", TitleTagGroup.SUBTITLE),
    SUB_CHT("繁中", TitleTagGroup.SUBTITLE),
    SUB_ZH("中字", TitleTagGroup.SUBTITLE),
    SUB_EN("英字", TitleTagGroup.SUBTITLE),

    MEDIA_SERIES("剧集", TitleTagGroup.MEDIA_TYPE),
    MEDIA_ANIME("动画", TitleTagGroup.MEDIA_TYPE),
    MEDIA_AUDIO("音频", TitleTagGroup.MEDIA_TYPE),
    MEDIA_IMAGE("镜像", TitleTagGroup.MEDIA_TYPE),
    MEDIA_DOC("文档", TitleTagGroup.MEDIA_TYPE),
    MEDIA_ADULT("成人", TitleTagGroup.MEDIA_TYPE),
    MEDIA_MOVIE("电影", TitleTagGroup.MEDIA_TYPE),
    ;

    fun facetMembership(): TitleFacetMembership = when (this) {
        RES_8K -> TitleFacetMembership.Resolution(label)
        RES_4K -> TitleFacetMembership.Resolution(label)
        RES_1080P -> TitleFacetMembership.Resolution(label)
        RES_720P -> TitleFacetMembership.Resolution(label)
        RES_480P -> TitleFacetMembership.Resolution(label)
        SRC_BLURAY -> TitleFacetMembership.Source(label)
        SRC_WEBDL -> TitleFacetMembership.Source(label)
        SRC_WEBRIP -> TitleFacetMembership.Source(label)
        SRC_HDTV -> TitleFacetMembership.Source(label)
        SRC_DVDRIP -> TitleFacetMembership.Source(label)
        HDR -> TitleFacetMembership.Hdr(umbrellaChip = "HDR", exactChip = label)
        HDR10 -> TitleFacetMembership.Hdr(umbrellaChip = "HDR", exactChip = label)
        DV -> TitleFacetMembership.Hdr(umbrellaChip = "HDR", exactChip = label)
        CODEC_AV1 -> TitleFacetMembership.DisplayOnly
        CODEC_HEVC -> TitleFacetMembership.DisplayOnly
        CODEC_H264 -> TitleFacetMembership.DisplayOnly
        CODEC_XVID -> TitleFacetMembership.DisplayOnly
        CODEC_FLAC -> TitleFacetMembership.DisplayOnly
        CODEC_AAC -> TitleFacetMembership.DisplayOnly
        SUB_BILINGUAL -> TitleFacetMembership.Subtitle(chineseChip = true)
        SUB_CHS -> TitleFacetMembership.Subtitle(chineseChip = true)
        SUB_CHT -> TitleFacetMembership.Subtitle(chineseChip = true)
        SUB_ZH -> TitleFacetMembership.Subtitle(chineseChip = true)
        SUB_EN -> TitleFacetMembership.Subtitle(chineseChip = false)
        MEDIA_SERIES -> TitleFacetMembership.MediaType(label)
        MEDIA_ANIME -> TitleFacetMembership.MediaType(label)
        MEDIA_AUDIO -> TitleFacetMembership.MediaType(label)
        MEDIA_IMAGE -> TitleFacetMembership.MediaType(label)
        MEDIA_DOC -> TitleFacetMembership.MediaType(label)
        MEDIA_ADULT -> TitleFacetMembership.MediaType(label)
        MEDIA_MOVIE -> TitleFacetMembership.MediaType(label)
    }

    fun matchesSourceChip(chip: String): Boolean = when (val membership = facetMembership()) {
        is TitleFacetMembership.Source -> membership.chip.equals(chip, ignoreCase = true)
        is TitleFacetMembership.Hdr ->
            membership.umbrellaChip.equals(chip, ignoreCase = true) ||
                membership.exactChip.equals(chip, ignoreCase = true)
        is TitleFacetMembership.Resolution,
        is TitleFacetMembership.Subtitle,
        is TitleFacetMembership.MediaType,
        TitleFacetMembership.DisplayOnly,
        -> false
    }

    fun matchesResolutionChip(chip: String): Boolean {
        val membership = facetMembership()
        return membership is TitleFacetMembership.Resolution && membership.chip.equals(chip, ignoreCase = true)
    }

    fun matchesMediaChip(chip: String): Boolean {
        val membership = facetMembership()
        return membership is TitleFacetMembership.MediaType && membership.chip.equals(chip, ignoreCase = true)
    }

    fun isChineseSubtitle(): Boolean {
        val membership = facetMembership()
        return membership is TitleFacetMembership.Subtitle && membership.chineseChip
    }

    companion object {
        private val byLabel = entries.associateBy { it.label }

        fun fromLabel(label: String?): TitleTag? {
            val key = label?.trim().orEmpty()
            if (key.isEmpty()) return null
            return byLabel[key]
        }

        fun requireFromLabel(label: String): TitleTag =
            fromLabel(label) ?: error("Unknown TitleTag label: $label")
    }
}

fun TitleMetadata.resolvedTags(): List<TitleTag> = listOfNotNull(
    TitleTag.fromLabel(resolution),
    TitleTag.fromLabel(source),
    TitleTag.fromLabel(hdr),
    TitleTag.fromLabel(codec),
    TitleTag.fromLabel(subtitle),
    TitleTag.fromLabel(mediaType),
)
