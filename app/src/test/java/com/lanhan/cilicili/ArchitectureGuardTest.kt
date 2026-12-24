package com.lanhan.cilicili

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Automated architectural guardrails enforcing clean layering, Dependency Inversion,
 * type-safe ViewModel state pipelines, and file-size budgets.
 */
class ArchitectureGuardTest {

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
    fun regexPatternsAreAndroidIcuSafe() {
        val root = mainSourceRoot()
        val regexLiteral = Regex("""Regex\("((?:\\.|[^"\\])*)"(?:,|\))""")
        val violations = mutableListOf<String>()

        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val content = file.readText(Charsets.UTF_8)
                regexLiteral.findAll(content).forEach { match ->
                    val kotlinEscaped = match.groupValues[1]
                    val pattern = kotlinEscaped
                        .replace("\\\\", "\u0000")
                        .replace("\\\"", "\"")
                        .replace("\u0000", "\\")
                    findUnescapedClosingBraceOutsideQuantifier(pattern)?.let { idx ->
                        violations += "${file.path}: unescaped '}' at index $idx in Regex(\"$pattern\")"
                    }
                }
            }

        assertTrue(
            "Found Android ICU-unsafe Regex patterns:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    private fun findUnescapedClosingBraceOutsideQuantifier(pattern: String): Int? {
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
            }
            if (!inCharClass && ch == '}') {
                return i
            }
            i += 1
        }
        return null
    }
}
