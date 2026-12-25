package com.lanhan.cilicili.ui.prism

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure Kotlin motion, placement, and interruption geometry for [PrismDropdownMenu],
 * ported directly from FlClash `prism_ui/lib/popup.dart` (`_PopupLayoutDelegate`,
 * `_openingOf`, `_paintFrame`, and `_paintReturn`).
 */
internal enum class PopupPlacement {
    /** Menu overlaps the trigger control from `anchor.top - 8.dp` ("button turns into menu"). */
    OverAnchor,
    /** Menu opens beneath the trigger control overlapping its bottom edge by `8.dp`. */
    BelowAnchor,
}

internal data class PopupClosingSnapshot(
    val platter: Rect,
    val radiusPx: Float,
    val droplet: Rect?,
    val progress: Float,
    val openTimeSec: Float,
)

internal data class PopupFrameGeometry(
    val platterRect: Rect,
    val platterRadiusPx: Float,
    val dropletRect: Rect?,
    val gooBlendPx: Float,
    val contentScale: Float,
    val contentAlpha: Float,
    val contentBlurDp: Float,
    val glyphAlpha: Float,
    val glyphBlurDp: Float,
    val glassMix: Float,
    val shadowStrength: Float,
    val rimStrengthBase: Float,
    val glassAlpha: Float,
    val allowRim: Boolean,
)

internal object PrismPopupMotion {
    const val AnchorOverlapDp = 8f
    const val ScreenMarginDp = 16f
    const val BlendMaxDp = 28f
    const val CardRadiusDp = 20f
    const val RimDepthDp = 8f
    private const val PlatterInControl = 0.41f
    private const val DropletShare = 0.25f
    private const val CornersDelaySec = 0.035f
    private const val CornersReachPerWidth = 0.36f
    private const val OpenContentBlurDp = 4.0f
    private const val OpenBlurBumpDp = 1.9f
    private const val ReturnMaxContentBlurDp = 8.0f
    private const val GlyphUnderAt = 0.25f
    private const val DropletContentOutSec = 0.10f
    private const val DropletGlyphInSec = 0.47f
    private const val DismissTotalSec = OverlaySprings.PopupDropletDismissMs / 1000f

    const val CornersDelay: Float = CornersDelaySec

    /**
     * Exact FlClash `_PopupLayoutDelegate.getPositionForChild` placement.
     * For [PopupPlacement.OverAnchor], anchors at `anchor.top - 8.dp` so the menu
     * visually replaces the control in place and clamps cleanly into safe insets.
     */
    fun resolvePopupTopLeft(
        anchorRect: Rect?,
        cardSize: Size,
        rootSize: Size,
        statusTopPx: Float,
        navBottomPx: Float,
        alignEnd: Boolean,
        placement: PopupPlacement,
        density: Density,
    ): Offset {
        val marginPx = with(density) { ScreenMarginDp.dp.toPx() }
        val overlapPx = with(density) { AnchorOverlapDp.dp.toPx() }
        val fallbackTopPx = statusTopPx + with(density) { 64.dp.toPx() }

        val rootW = rootSize.width.coerceAtLeast(cardSize.width + marginPx * 2f)
        val rootH = rootSize.height.coerceAtLeast(cardSize.height + statusTopPx + navBottomPx + marginPx * 2f)
        val minX = marginPx
        val maxX = (rootW - marginPx - cardSize.width).coerceAtLeast(minX)
        val safeMinY = statusTopPx + marginPx
        val maxY = (rootH - navBottomPx - marginPx - cardSize.height).coerceAtLeast(safeMinY)

        if (anchorRect == null || anchorRect.isEmpty) {
            return Offset(
                x = if (alignEnd) maxX else minX,
                y = fallbackTopPx.coerceIn(safeMinY, maxY),
            )
        }

        val rawX = if (alignEnd) anchorRect.right - cardSize.width else anchorRect.left
        val rawY = when (placement) {
            PopupPlacement.OverAnchor -> anchorRect.top - overlapPx
            PopupPlacement.BelowAnchor -> {
                val belowY = anchorRect.bottom - overlapPx
                val aboveY = anchorRect.top - cardSize.height + overlapPx
                when {
                    belowY <= maxY -> belowY
                    aboveY >= safeMinY -> aboveY
                    else -> maxY
                }
            }
        }
        val minY = if (placement == PopupPlacement.OverAnchor) {
            maxOf(statusTopPx, min(safeMinY, rawY))
        } else {
            safeMinY
        }
        return Offset(
            x = rawX.coerceIn(minX, maxX),
            y = rawY.coerceIn(minY, maxOf(minY, maxY)),
        )
    }

    /**
     * Exact FlClash `_openingOf` + `_paintFrame`: both `platter` and `droplet` move
     * under the same [openProgress] spring (`k=400, ζ=0.754`), and content scales uniformly.
     */
    fun computeOpeningFrame(
        elapsedSec: Float,
        openProgress: Float,
        cornerProgress: Float,
        anchorRect: Rect?,
        cardRect: Rect,
        density: Density,
        placement: PopupPlacement = PopupPlacement.OverAnchor,
    ): PopupFrameGeometry {
        val blendMaxPx = with(density) { BlendMaxDp.dp.toPx() }
        val cardRadiusPx = with(density) { CardRadiusDp.dp.toPx() }
        val rimDepthPx = with(density) { RimDepthDp.dp.toPx() }
        val dipRefPx = with(density) { 30.dp.toPx() }
        val dipBasePx = with(density) { 23.dp.toPx() }
        val fallbackAnchorSide = with(density) { 38.dp.toPx() }

        val cardW = cardRect.width.coerceAtLeast(1f)
        val cardH = cardRect.height.coerceAtLeast(1f)
        val cardCenter = cardRect.center
        val anchorCenter = anchorRect?.center ?: Offset(cardCenter.x, cardRect.top + 8f)
        val aW = anchorRect?.width ?: fallbackAnchorSide
        val aH = anchorRect?.height ?: fallbackAnchorSide
        val aMin = min(aW, aH)
        val beyondW = maxOf(0f, aW - aH)
        val beyondH = maxOf(0f, aH - aW)

        val p = openProgress
        val settled = p.coerceIn(0f, 1f)
        val startScale = (PlatterInControl * aMin / cardW).coerceIn(0.08f, 0.8f)
        val scale = startScale + (1f - startScale) * p
        val curH = cardW + (cardH - cardW) * p
        val toCardY = cardCenter.y - anchorCenter.y
        val distY = abs(toCardY)
        val signY = if (toCardY >= 0f) 1f else -1f
        val dipMultiplier = if (placement == PopupPlacement.OverAnchor) 1.0f else 0.5f
        val dip = if (anchorRect == null) {
            0f
        } else {
            signY * (min(1f, distY / dipRefPx) * dipBasePx + 0.124f * distY) *
                dipMultiplier * riseAndFall(elapsedSec, 0.098f, 3.3f)
        }

        val beyondKeep = (1f - p).coerceIn(0f, 1f)
        val cx = anchorCenter.x + (cardCenter.x - anchorCenter.x) * p
        val cy = anchorCenter.y + (cardCenter.y - anchorCenter.y) * p + dip
        val pw = maxOf(1f, cardW * scale + beyondW * beyondKeep)
        val ph = maxOf(1f, curH * scale + beyondH * beyondKeep)
        val platterRect = Rect(cx - pw * 0.5f, cy - ph * 0.5f, cx + pw * 0.5f, cy + ph * 0.5f)

        val corners = cardRadiusPx + cardW * CornersReachPerWidth * cornerProgress
        val platterRadiusPx = maxOf(1f, min(curH * 0.5f, corners) * scale)

        val dropletRect = if (anchorRect != null) {
            val dropScale = 1f + (DropletShare - 1f) * p
            val dw = maxOf(1f, aW * dropScale)
            val dh = maxOf(1f, aH * dropScale)
            val padIn = maxOf(aW, aH) * DropletShare * 0.5f + blendMaxPx + rimDepthPx
            val sunkX = anchorCenter.x + (cardCenter.x - anchorCenter.x) * DropletShare
            val sunkY = anchorCenter.y + (cardCenter.y - anchorCenter.y) * DropletShare
            val innerL = cardRect.left + padIn
            val innerR = cardRect.right - padIn
            val innerT = cardRect.top + padIn
            val innerB = cardRect.bottom - padIn
            val tx = if (innerL <= innerR) sunkX.coerceIn(innerL, innerR) else cardCenter.x
            val ty = if (innerT <= innerB) sunkY.coerceIn(innerT, innerB) else cardCenter.y
            val dcx = anchorCenter.x + (tx - anchorCenter.x) * p
            val dcy = anchorCenter.y + (ty - anchorCenter.y) * p
            Rect(dcx - dw * 0.5f, dcy - dh * 0.5f, dcx + dw * 0.5f, dcy + dh * 0.5f)
        } else {
            null
        }

        val contentScale = min(platterRect.width / cardW, platterRect.height / cardH).coerceAtLeast(0.05f)
        val contentU = ((settled - 0.12f) / 0.78f).coerceIn(0f, 1f)
        val contentAlpha = contentU * contentU * (3f - 2f * contentU)
        val blurBump = OpenBlurBumpDp * riseAndFall(elapsedSec, 0.069f, 2.1f)
        val contentBlurDp = sqrt((OpenContentBlurDp * (1f - settled)).let { it * it } + blurBump * blurBump)
        val under = min(1f, settled / GlyphUnderAt)

        return PopupFrameGeometry(
            platterRect = platterRect,
            platterRadiusPx = platterRadiusPx,
            dropletRect = dropletRect,
            gooBlendPx = blendMaxPx,
            contentScale = contentScale,
            contentAlpha = contentAlpha,
            contentBlurDp = contentBlurDp,
            glyphAlpha = (1f - under).coerceIn(0f, 1f),
            glyphBlurDp = OpenContentBlurDp * under,
            glassMix = settled,
            shadowStrength = settled,
            rimStrengthBase = settled,
            glassAlpha = 1f,
            allowRim = true,
        )
    }

    /**
     * Exact FlClash `_paintReturn`: starts from the exact [start] snapshot captured at
     * dismiss time (handling mid-open interruption seamlessly) and absorbs into the anchor.
     */
    fun computeReturnFrame(
        elapsedSec: Float,
        returnProgress: Float,
        start: PopupClosingSnapshot,
        anchorRect: Rect?,
        cardRect: Rect,
        density: Density,
    ): PopupFrameGeometry {
        val blendMaxPx = with(density) { BlendMaxDp.dp.toPx() }
        val dipCapPx = with(density) { 22.dp.toPx() }
        val liftCapPx = with(density) { 19.dp.toPx() }
        val fallbackAnchorSide = with(density) { 38.dp.toPx() }

        val from = start.platter
        val fromW = from.width.coerceAtLeast(1f)
        val fromH = from.height.coerceAtLeast(1f)
        val cardW = cardRect.width.coerceAtLeast(1f)
        val cardH = cardRect.height.coerceAtLeast(1f)
        val anchorCenter = anchorRect?.center ?: Offset(from.center.x, from.top + 8f)
        val aW = anchorRect?.width ?: fallbackAnchorSide
        val aH = anchorRect?.height ?: fallbackAnchorSide
        val aMin = min(aW, aH)
        val beyondW = maxOf(0f, aW - aH)
        val beyondH = maxOf(0f, aH - aW)

        val t = elapsedSec
        val ringing = 1f - ((t - 0.4f) / 0.1f).coerceIn(0f, 1f).let { it * it }
        val progress = 1f + (returnProgress - 1f) * ringing
        val remaining = (1f - progress).coerceIn(0f, 1f)

        val toCardY = from.center.y - anchorCenter.y
        val away = if (toCardY >= 0f) 1f else -1f
        val dip = min(0.21f * abs(toCardY), dipCapPx) * riseAndFall(t, 0.072f, 2.4f)
        val lift = min(0.25f * abs(toCardY), liftCapPx) * riseAndFall(t, 0.176f, 4.9f)

        val targetScale = (PlatterInControl * aMin / maxOf(fromW, fromH)).coerceIn(0.08f, 0.8f)
        val scale = 1f + (targetScale - 1f) * progress
        val beyondKeep = progress.coerceIn(0f, 1f)
        val cx = from.center.x + (anchorCenter.x - from.center.x) * progress
        val cy = from.center.y + (anchorCenter.y - from.center.y) * progress + away * dip * ringing
        val pw = maxOf(1f, fromW * scale + beyondW * beyondKeep)
        val ph = maxOf(1f, (fromH + (fromW - fromH) * progress) * scale + beyondH * beyondKeep)
        val platterRect = Rect(cx - pw * 0.5f, cy - ph * 0.5f, cx + pw * 0.5f, cy + ph * 0.5f)
        val platterRadiusPx = maxOf(1f, (start.radiusPx + (fromW * 0.5f - start.radiusPx) * progress) * scale)

        val dropletRect = if (anchorRect != null) {
            val fromDrop = start.droplet ?: Rect(
                left = (anchorCenter.x + (from.center.x - anchorCenter.x) * DropletShare) - aW * DropletShare * 0.5f,
                top = (anchorCenter.y + (from.center.y - anchorCenter.y) * DropletShare) - aH * DropletShare * 0.5f,
                right = (anchorCenter.x + (from.center.x - anchorCenter.x) * DropletShare) + aW * DropletShare * 0.5f,
                bottom = (anchorCenter.y + (from.center.y - anchorCenter.y) * DropletShare) + aH * DropletShare * 0.5f,
            )
            val dw = maxOf(1f, fromDrop.width + (aW - fromDrop.width) * progress)
            val dh = maxOf(1f, fromDrop.height + (aH - fromDrop.height) * progress)
            val dcx = fromDrop.center.x + (anchorCenter.x - fromDrop.center.x) * progress
            val dcy = fromDrop.center.y + (anchorCenter.y - fromDrop.center.y) * progress - away * lift * ringing
            Rect(dcx - dw * 0.5f, dcy - dh * 0.5f, dcx + dw * 0.5f, dcy + dh * 0.5f)
        } else {
            null
        }

        val absorbedU = ((t / DismissTotalSec - 0.6f) / 0.3f).coerceIn(0f, 1f)
        val absorbed = absorbedU * absorbedU * (3f - 2f * absorbedU)
        val gooBlendPx = blendMaxPx * min(1f, t / 0.05f) * (1f - absorbed)

        val outFrac = (t / DropletContentOutSec).coerceIn(0f, 1f)
        val oneMinusOut = 1f - outFrac
        val reveal = start.progress.coerceIn(0f, 1f) * (oneMinusOut * oneMinusOut)
        val contentScale = min(platterRect.width / cardW, platterRect.height / cardH).coerceAtLeast(0.05f)

        val glyphFrac = (t / DropletGlyphInSec).coerceIn(0f, 1f)
        val glyphEase = glyphFrac * glyphFrac * (3f - 2f * glyphFrac)
        val fadeU = ((t / DismissTotalSec - 0.72f) / 0.28f).coerceIn(0f, 1f)
        val fadeEase = fadeU * fadeU * (3f - 2f * fadeU)

        return PopupFrameGeometry(
            platterRect = platterRect,
            platterRadiusPx = platterRadiusPx,
            dropletRect = dropletRect,
            gooBlendPx = gooBlendPx,
            contentScale = contentScale,
            contentAlpha = reveal,
            contentBlurDp = ReturnMaxContentBlurDp * (1f - reveal),
            glyphAlpha = 0.2f + 0.8f * glyphEase,
            glyphBlurDp = 0f,
            glassMix = remaining,
            shadowStrength = remaining,
            rimStrengthBase = 0f,
            glassAlpha = if (anchorRect == null) remaining else (1f - fadeEase),
            allowRim = false,
        )
    }

    fun isCardMeasured(measuredCardSize: IntSize): Boolean = measuredCardSize != IntSize.Zero

    /**
     * Outside-tap dismiss is ignored while closing or before the card has a real size,
     * matching [PrismDropdownMenu]'s pointer gate.
     */
    fun shouldDismissDropdownOnOutsideTap(
        isClosing: Boolean,
        measuredCardSize: IntSize,
        cardRect: Rect,
        tapPosition: Offset,
    ): Boolean = !isClosing && isCardMeasured(measuredCardSize) && !cardRect.contains(tapPosition)

    /**
     * The real anchor stays visible until the morphing card is measured, then hides
     * only when a snapshot or fallback icon can replace it inside the droplet.
     */
    fun shouldHideDropdownAnchor(
        measuredCardSize: IntSize,
        hasSnapshot: Boolean,
        hasAnchorIcon: Boolean,
    ): Boolean = isCardMeasured(measuredCardSize) && (hasSnapshot || hasAnchorIcon)
}
