package com.lanhan.cilicili.ui.prism

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Automated guardrail preventing regression back to legacy industrial Instrument components.
 */
class DesignSystemLintTest {

    private val forbiddenSymbols = listOf(
        "InstrumentTheme",
        "InstrumentColors",
        "InstrumentHairline",
        "InstrumentVerticalHairline",
        "InstrumentTopBar",
        "InstrumentSwitch",
        "InstrumentSegmentedControl",
        "InstrumentDockBar",
        "VernierRulerSlider",
    )

    @Test
    fun uiSourcesContainNoLegacyInstrumentReferences() {
        val candidates = listOf(
            File("src/main/java/com/lanhan/cilicili"),
            File("app/src/main/java/com/lanhan/cilicili"),
        )
        val root = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate main source directory")

        val violations = mutableListOf<String>()
        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText(Charsets.UTF_8)
                forbiddenSymbols.forEach { symbol ->
                    if (text.contains(symbol)) {
                        violations += "${file.path}: contains legacy symbol `$symbol`"
                    }
                }
            }

        assertTrue(
            "Found legacy Instrument design references:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }
}
