package com.lanhan.cilicili

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Automated architectural guardrails enforcing clean layering, Dependency Inversion,
 * type-safe ViewModel state pipelines, and file-size budgets.
 */
class ArchitectureGuardTest {

    private val TitleTagEntries = listOf(
        "8K", "4K", "1080p", "720p", "480p",
        "BluRay", "WEB-DL", "WEBRip", "HDTV", "DVDRip",
        "HDR", "HDR10", "DV",
        "AV1", "HEVC", "H.264", "XviD", "FLAC", "AAC",
        "双语", "简中", "繁中", "中字", "英字",
        "剧集", "动画", "音频", "镜像", "文档", "成人", "电影",
    )

    private fun mainSourceRoot(): File {
        val candidates = listOf(
            File("src/main/java/com/lanhan/cilicili"),
            File("app/src/main/java/com/lanhan/cilicili"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate main source directory")
    }

    @Test
    fun domainLayerDoesNotDependOnDataUiDiOrRoom() {
        val domainDir = File(mainSourceRoot(), "domain")
        val forbiddenImports = listOf(
            "import com.lanhan.cilicili.data.",
            "import com.lanhan.cilicili.ui.",
            "import com.lanhan.cilicili.di.",
            "import androidx.room.",
        )

        val violations = mutableListOf<String>()
        domainDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                file.readLines(Charsets.UTF_8).forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    forbiddenImports.forEach { forbidden ->
                        if (trimmed.startsWith(forbidden)) {
                            violations += "${file.path}:${idx + 1}: forbidden import `$trimmed`"
                        }
                    }
                }
            }

        assertTrue(
            "Domain layer must stay free of data/ui/di/room dependencies:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun featureUiLayerDoesNotDependOnAppContainerOrRoomEntities() {
        val root = mainSourceRoot()
        val featureDirs = listOf(
            File(root, "ui/search"),
            File(root, "ui/sites"),
            File(root, "ui/settings"),
        )
        val forbiddenTokens = listOf(
            "AppContainer",
            "androidx.room.",
            "BookmarkEntity",
            "SearchHistoryEntity",
            "SettingsRepository",
        )

        val violations = mutableListOf<String>()
        featureDirs.forEach { dir ->
            dir.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { file ->
                    val content = file.readText(Charsets.UTF_8)
                    forbiddenTokens.forEach { token ->
                        if (content.contains(token)) {
                            violations += "${file.path}: forbidden reference `$token`"
                        }
                    }
                }
        }

        assertTrue(
            "Feature UI layer must depend on domain ports/models only:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun viewModelsUseTypeSafeCombineWithoutUncheckedCasts() {
        val root = mainSourceRoot()
        val forbiddenTokens = listOf(
            "@Suppress(\"UNCHECKED_CAST\")",
            "values[",
        )

        val violations = mutableListOf<String>()
        root.walkTopDown()
            .filter { it.isFile && it.name.endsWith("ViewModel.kt") }
            .forEach { file ->
                val content = file.readText(Charsets.UTF_8)
                forbiddenTokens.forEach { token ->
                    if (content.contains(token)) {
                        violations += "${file.path}: contains `$token`"
                    }
                }
            }

        assertTrue(
            "ViewModels must use type-safe Flow combine pipelines:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun noNonIconSourceFileExceedsMaxLineBudget() {
        val maxLines = 650
        val root = mainSourceRoot()
        val violations = mutableListOf<String>()

        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "CiliIcons.kt" }
            .forEach { file ->
                val lineCount = file.readLines(Charsets.UTF_8).size
                if (lineCount > maxLines) {
                    violations += "${file.path}: $lineCount lines (limit $maxLines)"
                }
            }

        assertTrue(
            "Source files exceeded $maxLines-line budget:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun noUnusedExplicitImportsInMainSources() {
        val root = mainSourceRoot()
        val allowedImplicitNames = setOf(
            "getValue",
            "setValue",
            "provideDelegate",
            "plus",
            "minus",
            "times",
            "div",
            "rem",
            "iterator",
            "contains",
            "get",
            "set",
            "invoke",
            "compareTo",
            "rangeTo",
            "inc",
            "dec",
            "unaryMinus",
            "unaryPlus",
            "not",
        )
        val componentRegex = Regex("component\\d+")
        val violations = mutableListOf<String>()

        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val lines = file.readLines(Charsets.UTF_8)
                val body = lines.filterNot { it.trim().startsWith("import ") }.joinToString("\n")
                lines.forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    if (!trimmed.startsWith("import ")) return@forEachIndexed
                    val spec = trimmed.removePrefix("import ").trim()
                    if (spec.endsWith(".*")) return@forEachIndexed
                    val symbol = if (" as " in spec) {
                        spec.substringAfter(" as ").trim()
                    } else {
                        spec.substringAfterLast('.').trim()
                    }
                    if (symbol in allowedImplicitNames || componentRegex.matches(symbol)) {
                        return@forEachIndexed
                    }
                    if (!Regex("\\b${Regex.escape(symbol)}\\b").containsMatchIn(body)) {
                        violations += "${file.path}:${idx + 1}: unused import `$trimmed`"
                    }
                }
            }

        assertTrue(
            "Found unused explicit imports (clean up after file splits/refactors):\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun searchViewModelSessionJobsUseRegistryInsteadOfRawLaunches() {
        val root = mainSourceRoot()
        val viewModel = File(root, "ui/search/SearchViewModel.kt").readText(Charsets.UTF_8)
        val retry = File(root, "ui/search/SearchSiteRetryController.kt").readText(Charsets.UTF_8)
        assertTrue(
            "SearchViewModel must own a SessionScopedJobRegistry",
            viewModel.contains("SessionScopedJobRegistry"),
        )
        assertTrue(
            "SearchSiteRetryController must launch through SessionScopedJobRegistry",
            retry.contains("SessionScopedJobRegistry") && retry.contains("jobs.launch("),
        )
        val forbidden = listOf("var searchJob", "var revealTimerJob", "searchJob = viewModelScope.launch")
        val hits = forbidden.filter { viewModel.contains(it) }
        assertTrue("SearchViewModel still uses unguarded session jobs: $hits", hits.isEmpty())
        val copyAllStart = viewModel.indexOf("fun copyAllBookmarkedMagnets()")
        val copyAllBody = if (copyAllStart >= 0) {
            extractBraceBlock(viewModel, viewModel.indexOf('{', copyAllStart))
        } else {
            ""
        }
        assertTrue(
            "copyAllBookmarkedMagnets must stay independent of search-session cancelAll",
            viewModel.contains("batchResolveJob") &&
                copyAllBody.contains("viewModelScope.launch") &&
                !copyAllBody.contains("sessionJobs"),
        )

        val sessionLaunchTokens = listOf(
            "searchStreaming",
            "searchSingleSite",
            "resolveMagnet",
            "previewDetailFiles",
            "_rawResults",
        )
        val violations = mutableListOf<String>()
        val launchRegex = Regex("""viewModelScope\.launch\s*\{""")
        launchRegex.findAll(viewModel).forEach { match ->
            val block = extractBraceBlock(viewModel, match.range.last)
            sessionLaunchTokens.forEach { token ->
                if (block.contains(token)) {
                    violations += "raw viewModelScope.launch writes session-bound state via `$token`"
                }
            }
        }
        assertTrue(
            "Session-bound SearchViewModel work must go through SessionScopedJobRegistry:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun proxyUriFormattingHasASingleSourceOfTruth() {
        val root = mainSourceRoot()
        val allowed = setOf(
            File(root, "domain/model/ProxyUri.kt").canonicalPath,
        )
        val forbiddenSnippets = listOf("socks5://", "socks://", "ProxyMode.SOCKS5 -> \"socks")
        val violations = mutableListOf<String>()
        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                if (file.canonicalPath in allowed) return@forEach
                val content = file.readText(Charsets.UTF_8)
                forbiddenSnippets.forEach { snippet ->
                    if (content.contains(snippet)) {
                        violations += "${file.path}: duplicate proxy URI snippet `$snippet`"
                    }
                }
                if (content.contains("bracketIpv6Host") && !content.contains("ProxyUri.bracketIpv6Host")) {
                    violations += "${file.path}: manual IPv6 proxy host bracketing"
                }
            }
        val factory = File(root, "data/network/HttpClientFactory.kt").readText(Charsets.UTF_8)
        val webView = File(root, "ui/components/WebViewProxySupport.kt").readText(Charsets.UTF_8)
        assertTrue("HttpClientFactory must format proxies through ProxyConfig.toProxyUri()", factory.contains("toProxyUri()"))
        assertTrue("WebViewProxySupport must format proxies through ProxyConfig.toProxyUri()", webView.contains("toProxyUri()"))
        assertTrue(
            "Proxy URI/bypass formatting must stay single-sourced:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun titleTagFacetMappingIsCompileTimeExhaustive() {
        val source = File(mainSourceRoot(), "domain/model/TitleTag.kt").readText(Charsets.UTF_8)
        assertTrue(source.contains("fun facetMembership(): TitleFacetMembership = when (this)"))
        assertTrue(
            "TitleTag.facetMembership must not use an else branch",
            !Regex("""fun facetMembership\(\): TitleFacetMembership = when \(this\) \{[\s\S]*?\n\s*else\s*->""").containsMatchIn(source),
        )
        TitleTagEntries.forEach { label ->
            assertTrue("TitleTag.kt missing enum label $label", source.contains("\"$label\""))
        }
    }

    @Test
    fun regexPatternsAreAndroidIcuSafe() {
        val root = mainSourceRoot()
        val violations = mutableListOf<String>()

        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val content = file.readText(Charsets.UTF_8)
                findAndroidIcuRegexViolations(content).forEach { msg ->
                    violations += "${file.path}: $msg"
                }
            }

        assertTrue(
            "Found Android ICU-unsafe Regex patterns:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun regexGuardCatchesKnownAndroidIcuFailures() {
        assertTrue(findAndroidIcuRegexViolations("""val r = Regex("\\{[^}]*}")""").isNotEmpty())
        assertTrue(
            findAndroidIcuRegexViolations(
                """
                val r = Regex(
                    "(foo{bar)",
                    RegexOption.IGNORE_CASE,
                )
                """.trimIndent(),
            ).isNotEmpty(),
        )
        assertTrue(findAndroidIcuRegexViolations("val r = Regex(\"\"\"\\{a}\"\"\")").isNotEmpty())
        assertTrue(findAndroidIcuRegexViolations("""val p = Pattern.compile("\\{[^}]*}")""").isNotEmpty())
        assertTrue(
            findAndroidIcuRegexViolations(
                """
                val a = Regex("\\[[^\\]]*\\]")
                val b = Regex("\\{[^}]*\\}")
                val c = Regex("[a-f0-9]{32,40}")
                """.trimIndent(),
            ).isEmpty(),
        )
    }

    private fun extractBraceBlock(source: String, openBraceIndex: Int): String {
        var depth = 0
        for (i in openBraceIndex until source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return source.substring(openBraceIndex, i + 1)
                }
            }
        }
        return source.substring(openBraceIndex)
    }

    private fun findAndroidIcuRegexViolations(source: String): List<String> {
        val regexCall = Regex(
            """(?:Regex|Pattern\.compile)\(\s*(?:\"\"\"([\s\S]*?)\"\"\"|"((?:\\.|[^"\\])*)")\s*[,)]""",
        )
        val violations = mutableListOf<String>()
        regexCall.findAll(source).forEach { match ->
            val rawTriple = match.groupValues[1]
            val pattern = if (rawTriple.isNotEmpty() || match.value.contains("\"\"\"")) {
                rawTriple
            } else {
                unescapeKotlinStringLiteral(match.groupValues[2])
            }
            findUnescapedBraceOutsideQuantifier(pattern)?.let { (brace, idx) ->
                violations += "unescaped '$brace' at index $idx in pattern \"$pattern\""
            }
            try {
                java.util.regex.Pattern.compile(pattern)
            } catch (e: java.util.regex.PatternSyntaxException) {
                violations += "invalid regex syntax in pattern \"$pattern\": ${e.description}"
            }
        }
        return violations
    }

    private fun unescapeKotlinStringLiteral(escaped: String): String {
        val out = StringBuilder(escaped.length)
        var i = 0
        while (i < escaped.length) {
            val ch = escaped[i]
            if (ch == '\\' && i + 1 < escaped.length) {
                val next = escaped[i + 1]
                when (next) {
                    '\\' -> out.append('\\')
                    '"' -> out.append('"')
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    't' -> out.append('\t')
                    else -> out.append('\\').append(next)
                }
                i += 2
            } else {
                out.append(ch)
                i += 1
            }
        }
        return out.toString()
    }

    private fun findUnescapedBraceOutsideQuantifier(pattern: String): Pair<Char, Int>? {
        var inCharClass = false
        var i = 0
        while (i < pattern.length) {
            val ch = pattern[i]
            if (ch == '\\') {
                i += 2
                continue
            }
            if (ch == '[' && !inCharClass) {
                inCharClass = true
                i += 1
                continue
            }
            if (ch == ']' && inCharClass) {
                inCharClass = false
                i += 1
                continue
            }
            if (!inCharClass && ch == '{') {
                val closeIdx = pattern.indexOf('}', i + 1)
                if (closeIdx > i + 1) {
                    val inside = pattern.substring(i + 1, closeIdx)
                    if (inside.matches(Regex("""\d+(?:,\d*)?"""))) {
                        i = closeIdx + 1
                        continue
                    }
                }
                return '{' to i
            }
            if (!inCharClass && ch == '}') {
                return '}' to i
            }
            i += 1
        }
        return null
    }
}
