package com.lanhan.cilicili.domain.update

import com.lanhan.cilicili.data.network.FetchResult
import com.lanhan.cilicili.data.network.SiteHttpFetcher
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSourceType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class ReleaseInfo(
    val versionName: String,
    val tagName: String,
    val title: String,
    val changelog: String,
    val downloadUrl: String,
    val htmlUrl: String,
    val hasUpdate: Boolean,
    val publishedAt: String = "",
)

@Serializable
internal data class GithubReleaseDto(
    @SerialName("tag_name")
    val tagName: String = "",
    @SerialName("name")
    val name: String? = null,
    @SerialName("body")
    val body: String? = null,
    @SerialName("published_at")
    val publishedAt: String? = null,
    @SerialName("html_url")
    val htmlUrl: String = "",
    @SerialName("assets")
    val assets: List<GithubReleaseAssetDto> = emptyList(),
)

@Serializable
internal data class GithubReleaseAssetDto(
    @SerialName("name")
    val name: String = "",
    @SerialName("browser_download_url")
    val browserDownloadUrl: String = "",
    @SerialName("content_type")
    val contentType: String? = null,
)

/**
 * Checks GitHub Releases Latest API for application updates and compares semantic versions.
 * Automatically falls back to `releases.atom` and `/releases/latest` web redirect when
 * `api.github.com` is rate-limited (e.g. HTTP 403/429 on shared VPN/proxy IPs).
 */
class AppUpdateChecker(
    private val fetcher: SiteHttpFetcher,
    private val latestReleaseApiUrl: String = GITHUB_LATEST_RELEASE_URL,
    private val releasesAtomUrl: String = GITHUB_RELEASES_ATOM_URL,
    private val latestReleaseWebUrl: String = GITHUB_LATEST_RELEASE_WEB_URL,
) {

    suspend fun checkForUpdate(currentVersion: String): Result<ReleaseInfo> {
        val primaryResult = fetchFromGithubApi(currentVersion)
        if (primaryResult.isSuccess) return primaryResult

        if (releasesAtomUrl.isNotBlank()) {
            val atomResult = fetchFromReleasesAtom(currentVersion)
            if (atomResult.isSuccess) return atomResult
        }

        if (latestReleaseWebUrl.isNotBlank()) {
            val webResult = fetchFromLatestRedirect(currentVersion)
            if (webResult.isSuccess) return webResult
        }

        return primaryResult
    }

    private suspend fun fetchFromGithubApi(currentVersion: String): Result<ReleaseInfo> {
        val rule = buildFetchRule(
            id = -2L,
            name = "GitHubReleaseApi",
            mainUrl = "https://api.github.com",
            url = latestReleaseApiUrl,
            sourceType = SiteSourceType.JSON_API,
            headers = mapOf(
                "Accept" to "application/vnd.github+json",
                "X-GitHub-Api-Version" to "2022-11-28",
            ),
        )
        return when (val res = fetcher.fetch(rule, latestReleaseApiUrl)) {
            is FetchResult.Success -> runCatching {
                parseReleaseJson(rawJson = res.html, currentVersion = currentVersion)
            }
            is FetchResult.HttpFailure -> {
                val hint = if (res.statusCode == 403 || res.statusCode == 429) {
                    "GitHub API 限流 (HTTP ${res.statusCode})"
                } else {
                    "GitHub API 响应失败 (${res.message})"
                }
                Result.failure(IllegalStateException(hint))
            }
            is FetchResult.NetworkFailure -> Result.failure(IllegalStateException(res.message))
            is FetchResult.ChallengeRequired -> Result.failure(
                IllegalStateException("访问受限 (HTTP ${res.statusCode})"),
            )
            is FetchResult.RedirectToMagnet -> Result.failure(IllegalStateException("非预期重定向"))
        }
    }

    private suspend fun fetchFromReleasesAtom(currentVersion: String): Result<ReleaseInfo> {
        val rule = buildFetchRule(
            id = -3L,
            name = "GitHubReleasesAtom",
            mainUrl = "https://github.com",
            url = releasesAtomUrl,
            sourceType = SiteSourceType.RSS,
            headers = mapOf("Accept" to "application/atom+xml, application/xml, text/xml;q=0.9"),
        )
        return when (val res = fetcher.fetch(rule, releasesAtomUrl)) {
            is FetchResult.Success -> runCatching {
                parseReleasesAtom(rawXml = res.html, currentVersion = currentVersion)
            }
            is FetchResult.HttpFailure -> Result.failure(IllegalStateException("Atom 源响应失败 (${res.message})"))
            is FetchResult.NetworkFailure -> Result.failure(IllegalStateException(res.message))
            is FetchResult.ChallengeRequired -> Result.failure(IllegalStateException("访问受限 (HTTP ${res.statusCode})"))
            is FetchResult.RedirectToMagnet -> Result.failure(IllegalStateException("非预期重定向"))
        }
    }

    private suspend fun fetchFromLatestRedirect(currentVersion: String): Result<ReleaseInfo> {
        val rule = buildFetchRule(
            id = -4L,
            name = "GitHubReleasesWeb",
            mainUrl = "https://github.com",
            url = latestReleaseWebUrl,
            sourceType = SiteSourceType.HTML,
            headers = emptyMap(),
        )
        return when (val res = fetcher.fetch(rule, latestReleaseWebUrl)) {
            is FetchResult.Success -> runCatching {
                parseReleaseFromRedirectUrl(finalUrl = res.finalUrl, currentVersion = currentVersion)
            }
            is FetchResult.HttpFailure -> Result.failure(IllegalStateException("发布页响应失败 (${res.message})"))
            is FetchResult.NetworkFailure -> Result.failure(IllegalStateException(res.message))
            is FetchResult.ChallengeRequired -> Result.failure(IllegalStateException("访问受限 (HTTP ${res.statusCode})"))
            is FetchResult.RedirectToMagnet -> Result.failure(IllegalStateException("非预期重定向"))
        }
    }

    private fun buildFetchRule(
        id: Long,
        name: String,
        mainUrl: String,
        url: String,
        sourceType: SiteSourceType,
        headers: Map<String, String>,
    ): SiteRule = SiteRule(
        id = id,
        name = name,
        info = "",
        enabled = true,
        sortOrder = 0,
        time = "",
        updateTime = "",
        method = "GET",
        mainUrl = mainUrl,
        searchUrl = url,
        headers = headers,
        sourceType = sourceType,
        groupExpr = "",
        titleExpr = "",
        dateExpr = "",
        sizeExpr = "",
        urlExpr = "",
        magnetExpr = "",
    )

    companion object {
        const val GITHUB_REPO_PATH = "SlackHan/CiliCili"
        const val GITHUB_LATEST_RELEASE_URL =
            "https://api.github.com/repos/$GITHUB_REPO_PATH/releases/latest"
        const val GITHUB_RELEASES_ATOM_URL =
            "https://github.com/$GITHUB_REPO_PATH/releases.atom"
        const val GITHUB_LATEST_RELEASE_WEB_URL =
            "https://github.com/$GITHUB_REPO_PATH/releases/latest"
        const val GITHUB_RELEASES_PAGE_URL =
            "https://github.com/$GITHUB_REPO_PATH/releases"

        private val RELEASE_TAG_URL_REGEX = Regex("/releases/tag/([^/?#]+)")

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        /**
         * Parses a GitHub Release JSON payload and evaluates whether it is newer than [currentVersion].
         */
        fun parseReleaseJson(rawJson: String, currentVersion: String): ReleaseInfo {
            val dto = json.decodeFromString<GithubReleaseDto>(rawJson)
            val rawTag = dto.tagName.trim()
            require(rawTag.isNotEmpty()) { "Release 响应缺少 tag_name" }

            val normalizedVersion = normalizeVersionName(rawTag)
            val fallbackHtmlUrl = dto.htmlUrl.trim().ifEmpty { GITHUB_RELEASES_PAGE_URL }
            val apkAssetUrl = dto.assets
                .firstOrNull { asset ->
                    val url = asset.browserDownloadUrl.trim()
                    url.isNotEmpty() && (
                        url.endsWith(".apk", ignoreCase = true) ||
                            asset.name.trim().endsWith(".apk", ignoreCase = true)
                        )
                }
                ?.browserDownloadUrl
                ?.trim()

            val downloadUrl = apkAssetUrl?.takeIf { it.isNotEmpty() } ?: fallbackHtmlUrl
            val title = dto.name?.trim()?.takeIf { it.isNotEmpty() } ?: rawTag
            val changelog = dto.body?.trim()?.takeIf { it.isNotEmpty() } ?: "暂无版本变更说明"
            val hasUpdate = isNewerVersion(currentVersion = currentVersion, latestTag = rawTag)

            return ReleaseInfo(
                versionName = normalizedVersion,
                tagName = rawTag,
                title = title,
                changelog = changelog,
                downloadUrl = downloadUrl,
                htmlUrl = fallbackHtmlUrl,
                hasUpdate = hasUpdate,
                publishedAt = dto.publishedAt?.trim().orEmpty(),
            )
        }

        /**
         * Parses GitHub's `releases.atom` feed (immune to `api.github.com` 60 req/hr IP rate limit)
         * and selects the latest stable release entry.
         */
        fun parseReleasesAtom(rawXml: String, currentVersion: String): ReleaseInfo {
            val doc = Jsoup.parse(rawXml.trim(), GITHUB_RELEASES_PAGE_URL, Parser.xmlParser())
            val entries = doc.select("entry")
            require(entries.isNotEmpty()) { "Atom 响应未包含发布记录" }

            val parsedCandidates = entries.mapNotNull { entry ->
                val linkHref = entry.selectFirst("link[href]")?.attr("href")?.trim().orEmpty()
                val idText = entry.selectFirst("id")?.text()?.trim().orEmpty()
                val rawTag = extractTagFromUrl(linkHref)
                    ?: idText.substringAfterLast('/', "").trim().takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null

                val htmlUrl = linkHref.ifBlank { "https://github.com/$GITHUB_REPO_PATH/releases/tag/$rawTag" }
                val title = entry.selectFirst("title")?.text()?.trim().orEmpty().ifBlank { rawTag }
                val updated = entry.selectFirst("updated")?.text()?.trim().orEmpty()
                val rawContent = entry.selectFirst("content")?.text().orEmpty()
                val changelog = htmlFragmentToPlainText(rawContent).ifBlank { "暂无版本变更说明" }

                ReleaseInfo(
                    versionName = normalizeVersionName(rawTag),
                    tagName = rawTag,
                    title = title,
                    changelog = changelog,
                    downloadUrl = buildDefaultApkDownloadUrl(rawTag),
                    htmlUrl = htmlUrl,
                    hasUpdate = isNewerVersion(currentVersion = currentVersion, latestTag = rawTag),
                    publishedAt = updated,
                )
            }

            require(parsedCandidates.isNotEmpty()) { "Atom 响应缺少有效版本标签" }
            return parsedCandidates.firstOrNull { !isPreReleaseTag(it.tagName) }
                ?: parsedCandidates.first()
        }

        /**
         * Builds a [ReleaseInfo] from the final redirected URL of `/releases/latest`
         * (e.g. `https://github.com/SlackHan/CiliCili/releases/tag/v1.6.0`).
         */
        fun parseReleaseFromRedirectUrl(finalUrl: String, currentVersion: String): ReleaseInfo {
            val rawTag = extractTagFromUrl(finalUrl)
                ?: throw IllegalArgumentException("无法从发布页地址解析版本号: $finalUrl")
            return ReleaseInfo(
                versionName = normalizeVersionName(rawTag),
                tagName = rawTag,
                title = "CiliCili $rawTag",
                changelog = "当前经由 GitHub 网页通道检测到新版本，点击下方按钮可直接下载 APK，或在发布页查看完整变更记录。",
                downloadUrl = buildDefaultApkDownloadUrl(rawTag),
                htmlUrl = finalUrl.trim().ifBlank { "https://github.com/$GITHUB_REPO_PATH/releases/tag/$rawTag" },
                hasUpdate = isNewerVersion(currentVersion = currentVersion, latestTag = rawTag),
                publishedAt = "",
            )
        }

        internal fun buildDefaultApkDownloadUrl(tagName: String): String =
            "https://github.com/$GITHUB_REPO_PATH/releases/download/$tagName/CiliCili-$tagName.apk"

        private fun extractTagFromUrl(url: String): String? {
            val encoded = RELEASE_TAG_URL_REGEX.find(url)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { it.isNotEmpty() } ?: return null
            return runCatching { URLDecoder.decode(encoded, StandardCharsets.UTF_8.name()) }
                .getOrDefault(encoded)
                .trim()
                .takeIf { it.isNotEmpty() }
        }

        private fun isPreReleaseTag(rawTag: String): Boolean =
            rawTag.trim().removePrefix("v").removePrefix("V").contains('-')

        private fun htmlFragmentToPlainText(rawHtml: String): String {
            if (rawHtml.isBlank()) return ""
            val doc = Jsoup.parseBodyFragment(rawHtml)
            doc.select("br").after("\\n")
            doc.select("p, h1, h2, h3, h4, li").after("\\n")
            doc.select("li").prepend("- ")
            return doc.text()
                .replace("\\n", "\n")
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
        }

        /**
         * Compares [currentVersion] and [latestTag] semantically (`MAJOR.MINOR.PATCH`).
         * Automatically strips leading `v`/`V` prefixes and any pre-release (`-alpha`, `-rc.1`)
         * or build metadata (`+build`) suffixes.
         */
        fun isNewerVersion(currentVersion: String, latestTag: String): Boolean {
            val currentSegments = parseVersionSegments(currentVersion)
            val latestSegments = parseVersionSegments(latestTag)
            if (latestSegments.isEmpty()) return false
            if (currentSegments.isEmpty()) return true

            val maxSegments = maxOf(3, currentSegments.size, latestSegments.size)
            for (i in 0 until maxSegments) {
                val cur = currentSegments.getOrElse(i) { 0 }
                val lat = latestSegments.getOrElse(i) { 0 }
                if (lat > cur) return true
                if (lat < cur) return false
            }
            return false
        }

        internal fun normalizeVersionName(rawTag: String): String {
            val trimmed = rawTag.trim().removePrefix("v").removePrefix("V").trim()
            return trimmed.ifEmpty { rawTag.trim() }
        }

        internal fun parseVersionSegments(raw: String): List<Int> {
            val cleaned = raw
                .trim()
                .removePrefix("v")
                .removePrefix("V")
                .trim()
                .substringBefore('-')
                .substringBefore('+')
                .trim()
            if (cleaned.isEmpty()) return emptyList()
            val parts = cleaned.split('.')
            if (parts.any { it.isEmpty() || it.toIntOrNull() == null }) {
                return emptyList()
            }
            return parts.map { it.toInt() }
        }
    }
}
