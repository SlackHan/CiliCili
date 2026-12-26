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

    private fun mainSourceRoot(): File {
        val candidates = listOf(
            File("src/main/java/com/lanhan/cilicili"),
            File("app/src/main/java/com/lanhan/cilicili"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate main source directory")
    }

    @Test
    fun uiSourcesContainNoLegacyInstrumentReferences() {
        val root = mainSourceRoot()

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

    @Test
    fun overlayRimRequiresBoundsAndAdditiveBlend() {
        val optics = File(mainSourceRoot(), "ui/prism/PrismGlassOptics.kt").readText(Charsets.UTF_8)
        val fnStart = optics.indexOf("drawFlClashOverlayRim(")
        assertTrue("Expected drawFlClashOverlayRim in PrismGlassOptics.kt", fnStart >= 0)
        val fnBody = optics.substring(fnStart)
        val signature = fnBody.substringBefore('{')

        assertTrue(
            "drawFlClashOverlayRim must require explicit `bounds: Rect` (no default to full-canvas size)",
            signature.contains("bounds: Rect") && !signature.contains("bounds: Rect ="),
        )
        assertTrue("Overlay rim sheen must align vertically to bounds.top", fnBody.contains("bounds.top"))
        assertTrue("Overlay rim sheen must align vertically to bounds.bottom", fnBody.contains("bounds.bottom"))
        assertTrue("Overlay rim sheen must use PorterDuff.Mode.ADD", fnBody.contains("PorterDuff.Mode.ADD"))
    }

    @Test
    fun dropdownMenuGuardsOverlayUnmountAndAnchorHandoff() {
        val menu = File(mainSourceRoot(), "ui/prism/PrismDropdownMenu.kt").readText(Charsets.UTF_8)
        assertTrue(
            "PrismDropdownMenu must guard RegisterPrismOverlay against 1-frame stale flash after unmount",
            menu.contains("if (!isMounted) return@RegisterPrismOverlay"),
        )
        assertTrue(
            "PrismDropdownMenu must remove overlay synchronously on close completion",
            menu.contains("host?.remove(overlayId)"),
        )
        val hideBlockStart = menu.indexOf("isMounted = true")
        assertTrue("Expected `isMounted = true` in PrismDropdownMenu open branch", hideBlockStart >= 0)
        val preLoop = menu.substring(hideBlockStart, menu.indexOf("var lastNs = 0L", hideBlockStart))
        assertTrue(
            "Anchor handoff before animation loop must wait for measuredCardSize != IntSize.Zero",
            preLoop.contains("measuredCardSize != IntSize.Zero"),
        )
    }

    @Test
    fun searchResultsBodyNeverRendersLoadMoreFooterWhileEmpty() {
        val src = File(mainSourceRoot(), "ui/search/SearchResultsBody.kt").readText(Charsets.UTF_8)
        val marker = """item(key = "load_more_footer")"""
        val footerIndices = Regex(Regex.escape(marker)).findAll(src).map { it.range.first }.toList()
        assertTrue("Expected load_more_footer item in SearchResultsBody.kt", footerIndices.isNotEmpty())

        val guardStart = src.indexOf("if (results.isEmpty() && state.isSearching)")
        assertTrue("Expected empty-loading branch in SearchResultsBody.kt", guardStart >= 0)
        val ifBlockEnd = findMatchingCloseBrace(src, src.indexOf('{', guardStart))
        val elseIfStart = src.indexOf("else if (results.isEmpty())", ifBlockEnd)
        assertTrue("Expected empty-state branch in SearchResultsBody.kt", elseIfStart >= 0)
        val elseIfEnd = findMatchingCloseBrace(src, src.indexOf('{', elseIfStart))
        val elseOpen = src.indexOf('{', src.indexOf("else", elseIfEnd))
        val elseClose = findMatchingCloseBrace(src, elseOpen)

        footerIndices.forEach { idx ->
            assertTrue(
                "load_more_footer at offset $idx must live strictly inside the non-empty else branch [$elseOpen..$elseClose]",
                idx in elseOpen..elseClose,
            )
        }
    }

    @Test
    fun frameLoopsUseSharedClampedFrameDelta() {
        val files = listOf(
            "ui/prism/PrismDropdownMenu.kt",
            "ui/prism/PrismAlertDialog.kt",
            "ui/prism/PrismBottomSheet.kt",
            "ui/prism/PrismNavigationDock.kt",
            "ui/prism/PrismElasticPress.kt",
            "ui/prism/PrismControls.kt",
        )
        val violations = mutableListOf<String>()
        files.forEach { rel ->
            val text = File(mainSourceRoot(), rel).readText(Charsets.UTF_8)
            if (!text.contains("frameDeltaSec(")) {
                violations += "$rel: missing shared frameDeltaSec(...) helper"
            }
            if (text.contains("(ns - lastNs) / 1_000_000_000.0")) {
                violations += "$rel: raw unclamped frame delta computation"
            }
        }
        assertTrue(
            "All spring/overlay frame loops must use shared clamped frameDeltaSec:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun liquidGlassTierThresholdsStayCentralized() {
        val root = mainSourceRoot()
        val backdrop = File(root, "ui/prism/PrismGlassBackdrop.kt").readText(Charsets.UTF_8)

        val resolverStart = backdrop.indexOf("fun resolveLiquidGlassTier(")
        assertTrue("Expected resolveLiquidGlassTier in PrismGlassBackdrop.kt", resolverStart >= 0)
        val resolverBody = backdrop.substring(resolverStart, backdrop.indexOf('}', resolverStart))
        val agslIdx = resolverBody.indexOf("sdkInt >= Build.VERSION_CODES.TIRAMISU -> LiquidGlassTier.AgslRefraction")
        val blurIdx = resolverBody.indexOf("sdkInt >= Build.VERSION_CODES.S -> LiquidGlassTier.RenderEffectBlur")
        val frostedIdx = resolverBody.indexOf("else -> LiquidGlassTier.FrostedFallback")
        assertTrue("AGSL tier must start at API 33 (TIRAMISU)", agslIdx >= 0)
        assertTrue("RenderEffect blur tier must start at API 31 (S)", blurIdx > agslIdx)
        assertTrue("Lower API levels must fall back to the frosted tier", frostedIdx > blurIdx)

        assertTrue(
            "supportsRenderEffectBlur must derive from the shared tier resolver",
            backdrop.contains("resolveLiquidGlassTier(sdkInt) != LiquidGlassTier.FrostedFallback"),
        )
        assertTrue(
            "supportsAgslRefraction must derive from the shared tier resolver",
            backdrop.contains("resolveLiquidGlassTier(sdkInt) == LiquidGlassTier.AgslRefraction"),
        )

        // Glass surfaces must route tier decisions through the shared helpers, never raw SDK checks.
        val rawSdkCheck = Regex("""SDK_INT\s*(>=|>|<=|<|==)\s*Build\.VERSION_CODES\.(S|S_V2|TIRAMISU)\b""")
        val violations = mutableListOf<String>()
        listOf(
            "ui/prism/PrismGlassBackdrop.kt",
            "ui/prism/PrismGlassSurfaces.kt",
            "ui/prism/PrismGooGlassCanvas.kt",
        ).forEach { rel ->
            val text = File(root, rel).readText(Charsets.UTF_8)
            rawSdkCheck.findAll(text).forEach { match ->
                violations += "$rel: raw liquid glass tier check ${match.value}"
            }
        }
        assertTrue(
            "Liquid glass tier thresholds must stay in resolveLiquidGlassTier:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )

        val surfaces = File(root, "ui/prism/PrismGlassSurfaces.kt").readText(Charsets.UTF_8)
        val goo = File(root, "ui/prism/PrismGooGlassCanvas.kt").readText(Charsets.UTF_8)
        assertTrue("PrismGlassSurface must sample via canSampleLiveBackdrop", surfaces.contains("canSampleLiveBackdrop("))
        assertTrue(
            "PrismLensGlass must keep its AGSL-only live sampling via canSampleLiveLensBackdrop",
            surfaces.contains("canSampleLiveLensBackdrop(hasBackdrop = backdropState != null)"),
        )
        assertTrue("PrismGooGlassCanvas must sample via canSampleLiveBackdrop", goo.contains("canSampleLiveBackdrop("))
    }

    private fun findMatchingCloseBrace(src: String, openBraceIdx: Int): Int {
        require(openBraceIdx >= 0 && src[openBraceIdx] == '{') { "Expected '{' at index $openBraceIdx" }
        var depth = 0
        for (i in openBraceIdx until src.length) {
            when (src[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        error("Unmatched '{' at index $openBraceIdx")
    }
}
