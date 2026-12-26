package com.lanhan.cilicili.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Cohesive SF-Symbols-inspired vector icon set (`24×24` optical grid, generous margin,
 * balanced rounded strokes & smooth geometric fills). Zero `material-icons-extended` bloat.
 */
object CiliIcons {
    private val ink = SolidColor(Color.Black)

    private fun iconBuilder(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    /**
     * Generates a silky Apple-style smooth gear perimeter (`tanh`-rounded lobes)
     * with zero sharp polygonal tooth corners.
     */
    private fun PathBuilder.appendSmoothGear(
        cx: Float = 12f,
        cy: Float = 12f,
        teeth: Int = 8,
        midR: Float = 8.45f,
        ampR: Float = 1.45f,
        sharpness: Float = 3.2f,
        samples: Int = 96,
    ) {
        val twoPi = (2.0 * PI).toFloat()
        for (i in 0 until samples) {
            val theta = (i.toFloat() / samples) * twoPi
            val wave = tanh((sharpness * cos((teeth * theta).toDouble()))).toFloat()
            val r = midR + ampR * wave
            val x = cx + r * cos(theta)
            val y = cy + r * sin(theta)
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    val Search: ImageVector by lazy {
        iconBuilder("Search") {
            path(
                stroke = ink,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(10.6f, 4.1f)
                arcToRelative(6.5f, 6.5f, 0f, true, true, 0f, 13.0f)
                arcToRelative(6.5f, 6.5f, 0f, true, true, 0f, -13.0f)
                moveTo(15.4f, 15.4f)
                lineTo(19.9f, 19.9f)
            }
        }
    }

    val SearchSelected: ImageVector by lazy {
        iconBuilder("SearchSelected") {
            path(
                stroke = ink,
                strokeLineWidth = 2.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(10.6f, 4.2f)
                arcToRelative(6.4f, 6.4f, 0f, true, true, 0f, 12.8f)
                arcToRelative(6.4f, 6.4f, 0f, true, true, 0f, -12.8f)
            }
            path(
                stroke = ink,
                strokeLineWidth = 3.15f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(15.35f, 15.35f)
                lineTo(19.9f, 19.9f)
            }
        }
    }

    /** Sleek isometric cube with generous interior rhythm (Nodes / Indexers). */
    val Nodes: ImageVector by lazy {
        iconBuilder("Nodes") {
            path(
                stroke = ink,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(11.1f, 3.65f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, 1.8f, 0f)
                lineTo(19.1f, 7.2f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, 0.9f, 1.56f)
                verticalLineTo(15.24f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, -0.9f, 1.56f)
                lineTo(12.9f, 20.35f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, -1.8f, 0f)
                lineTo(4.9f, 16.8f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, -0.9f, -1.56f)
                verticalLineTo(8.76f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, 0.9f, -1.56f)
                close()
                moveTo(4.4f, 7.85f)
                lineTo(12f, 12.1f)
                lineTo(19.6f, 7.85f)
                moveTo(12f, 12.1f)
                verticalLineTo(20.4f)
            }
        }
    }

    /** Solid rounded-seam isometric cube matching bold dock weight. */
    val NodesSelected: ImageVector by lazy {
        iconBuilder("NodesSelected") {
            path(fill = ink) {
                // Top diamond facet with gentle rounded corners
                moveTo(12f, 3.15f)
                lineTo(19.4f, 7.35f)
                lineTo(12f, 11.4f)
                lineTo(4.6f, 7.35f)
                close()
            }
            path(fill = ink) {
                // Left facet separated by clean negative-space channel
                moveTo(3.9f, 8.6f)
                lineTo(11.15f, 12.7f)
                lineTo(11.15f, 20.6f)
                lineTo(4.7f, 16.95f)
                arcToRelative(1.6f, 1.6f, 0f, false, true, -0.8f, -1.38f)
                close()
            }
            path(fill = ink) {
                // Right facet separated by clean negative-space channel
                moveTo(20.1f, 8.6f)
                lineTo(20.1f, 15.57f)
                arcToRelative(1.6f, 1.6f, 0f, false, true, -0.8f, 1.38f)
                lineTo(12.85f, 20.6f)
                lineTo(12.85f, 12.7f)
                close()
            }
        }
    }

    /** Smooth `tanh`-lobe rounded gear (outlined). */
    val Settings: ImageVector by lazy {
        iconBuilder("Settings") {
            path(
                stroke = ink,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                appendSmoothGear(midR = 8.25f, ampR = 1.35f, sharpness = 2.8f, samples = 80)
            }
            path(
                stroke = ink,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 8.9f)
                arcToRelative(3.1f, 3.1f, 0f, true, true, 0f, 6.2f)
                arcToRelative(3.1f, 3.1f, 0f, true, true, 0f, -6.2f)
            }
        }
    }

    /** Smooth `tanh`-lobe rounded gear (solid EvenOdd). */
    val SettingsSelected: ImageVector by lazy {
        iconBuilder("SettingsSelected") {
            path(fill = ink, pathFillType = PathFillType.EvenOdd) {
                appendSmoothGear(midR = 8.8f, ampR = 1.55f, sharpness = 3.0f, samples = 96)
                moveTo(12f, 8.4f)
                arcToRelative(3.6f, 3.6f, 0f, true, true, 0f, 7.2f)
                arcToRelative(3.6f, 3.6f, 0f, true, true, 0f, -7.2f)
                close()
            }
        }
    }

    val Bookmark: ImageVector by lazy {
        iconBuilder("Bookmark") {
            path(fill = ink) {
                moveTo(7.2f, 3.5f)
                horizontalLineTo(16.8f)
                arcToRelative(2.2f, 2.2f, 0f, false, true, 2.2f, 2.2f)
                verticalLineTo(20.1f)
                arcToRelative(0.8f, 0.8f, 0f, false, true, -1.25f, 0.66f)
                lineTo(12f, 16.9f)
                lineTo(6.25f, 20.76f)
                arcToRelative(0.8f, 0.8f, 0f, false, true, -1.25f, -0.66f)
                verticalLineTo(5.7f)
                arcToRelative(2.2f, 2.2f, 0f, false, true, 2.2f, -2.2f)
                close()
            }
        }
    }

    val BookmarkOutline: ImageVector by lazy {
        iconBuilder("BookmarkOutline") {
            path(
                stroke = ink,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7.6f, 4.0f)
                horizontalLineTo(16.4f)
                arcToRelative(1.9f, 1.9f, 0f, false, true, 1.9f, 1.9f)
                verticalLineTo(19.8f)
                lineTo(12f, 16.1f)
                lineTo(5.7f, 19.8f)
                verticalLineTo(5.9f)
                arcToRelative(1.9f, 1.9f, 0f, false, true, 1.9f, -1.9f)
                close()
            }
        }
    }

    val Check: ImageVector by lazy {
        iconBuilder("Check") {
            path(
                stroke = ink,
                strokeLineWidth = 2.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.2f, 12.6f)
                lineTo(9.8f, 17.2f)
                lineTo(18.8f, 7.2f)
            }
        }
    }

    val Close: ImageVector by lazy {
        iconBuilder("Close") {
            path(stroke = ink, strokeLineWidth = 2.25f, strokeLineCap = StrokeCap.Round) {
                moveTo(6.5f, 6.5f)
                lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f)
                lineTo(6.5f, 17.5f)
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        iconBuilder("ArrowBack") {
            path(
                stroke = ink,
                strokeLineWidth = 2.25f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(14.8f, 5.5f)
                lineTo(8.3f, 12f)
                lineTo(14.8f, 18.5f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        iconBuilder("ChevronRight") {
            path(
                stroke = ink,
                strokeLineWidth = 2.15f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9.2f, 6.2f)
                lineTo(15.0f, 12f)
                lineTo(9.2f, 17.8f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        iconBuilder("Plus") {
            path(stroke = ink, strokeLineWidth = 2.25f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 5.2f)
                verticalLineTo(18.8f)
                moveTo(5.2f, 12f)
                horizontalLineTo(18.8f)
            }
        }
    }

    val MoreVert: ImageVector by lazy {
        iconBuilder("MoreVert") {
            path(fill = ink) {
                moveTo(12f, 4.9f); arcToRelative(1.65f, 1.65f, 0f, true, true, 0f, 3.3f); arcToRelative(1.65f, 1.65f, 0f, true, true, 0f, -3.3f)
                moveTo(12f, 10.35f); arcToRelative(1.65f, 1.65f, 0f, true, true, 0f, 3.3f); arcToRelative(1.65f, 1.65f, 0f, true, true, 0f, -3.3f)
                moveTo(12f, 15.8f); arcToRelative(1.65f, 1.65f, 0f, true, true, 0f, 3.3f); arcToRelative(1.65f, 1.65f, 0f, true, true, 0f, -3.3f)
            }
        }
    }

    /** Balanced iOS-style horizontal ellipsis for top-bar pill capsules paired with `+`. */
    val MoreHoriz: ImageVector by lazy {
        iconBuilder("MoreHoriz") {
            path(fill = ink) {
                moveTo(5.6f, 10.25f); arcToRelative(1.75f, 1.75f, 0f, true, true, 0f, 3.5f); arcToRelative(1.75f, 1.75f, 0f, true, true, 0f, -3.5f)
                moveTo(12f, 10.25f); arcToRelative(1.75f, 1.75f, 0f, true, true, 0f, 3.5f); arcToRelative(1.75f, 1.75f, 0f, true, true, 0f, -3.5f)
                moveTo(18.4f, 10.25f); arcToRelative(1.75f, 1.75f, 0f, true, true, 0f, 3.5f); arcToRelative(1.75f, 1.75f, 0f, true, true, 0f, -3.5f)
            }
        }
    }

    /** Apple SF `arrow.up.arrow.down` dual vertical sort arrows — clean & legible at 14-18.dp. */
    val Sort: ImageVector by lazy {
        iconBuilder("Sort") {
            path(
                stroke = ink,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Up arrow on left
                moveTo(8.0f, 18.0f)
                verticalLineTo(6.2f)
                moveTo(4.8f, 9.4f)
                lineTo(8.0f, 6.2f)
                lineTo(11.2f, 9.4f)
                // Down arrow on right
                moveTo(16.0f, 6.0f)
                verticalLineTo(17.8f)
                moveTo(12.8f, 14.6f)
                lineTo(16.0f, 17.8f)
                lineTo(19.2f, 14.6f)
            }
        }
    }

    /** Apple SF `line.3.horizontal.decrease` tapered capsule filter bars. */
    val Filter: ImageVector by lazy {
        iconBuilder("Filter") {
            path(stroke = ink, strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round) {
                moveTo(4.5f, 7.0f); horizontalLineTo(19.5f)
                moveTo(7.5f, 12.0f); horizontalLineTo(16.5f)
                moveTo(10.2f, 17.0f); horizontalLineTo(13.8f)
            }
        }
    }

    /** Crisp filled palette silhouette with clean EvenOdd color wells (Settings -> 外观). */
    val Palette: ImageVector by lazy {
        iconBuilder("Palette") {
            path(fill = ink, pathFillType = PathFillType.EvenOdd) {
                // Balanced rounded artist palette body
                moveTo(12f, 3.2f)
                curveTo(7.05f, 3.2f, 3.2f, 6.95f, 3.2f, 11.8f)
                curveTo(3.2f, 16.5f, 6.95f, 20.4f, 11.75f, 20.4f)
                curveTo(13.25f, 20.4f, 14.3f, 19.35f, 14.3f, 18.0f)
                curveTo(14.3f, 17.35f, 14.0f, 16.8f, 13.65f, 16.4f)
                curveTo(13.2f, 15.88f, 13.55f, 15.05f, 14.25f, 15.05f)
                horizontalLineTo(16.65f)
                curveTo(19.2f, 15.05f, 20.8f, 13.25f, 20.8f, 10.9f)
                curveTo(20.8f, 6.6f, 16.95f, 3.2f, 12f, 3.2f)
                close()
                // Clean EvenOdd circular swatch wells
                moveTo(8.1f, 10.4f); arcToRelative(1.45f, 1.45f, 0f, true, true, 0f, 2.9f); arcToRelative(1.45f, 1.45f, 0f, true, true, 0f, -2.9f); close()
                moveTo(10.3f, 6.5f); arcToRelative(1.45f, 1.45f, 0f, true, true, 0f, 2.9f); arcToRelative(1.45f, 1.45f, 0f, true, true, 0f, -2.9f); close()
                moveTo(14.8f, 7.2f); arcToRelative(1.45f, 1.45f, 0f, true, true, 0f, 2.9f); arcToRelative(1.45f, 1.45f, 0f, true, true, 0f, -2.9f); close()
                moveTo(17.1f, 10.8f); arcToRelative(1.35f, 1.35f, 0f, true, true, 0f, 2.7f); arcToRelative(1.35f, 1.35f, 0f, true, true, 0f, -2.7f); close()
            }
        }
    }

    /** Apple-Intelligence concave 4-point sparkle + delicate secondary star. */
    val Sparkle: ImageVector by lazy {
        iconBuilder("Sparkle") {
            path(fill = ink) {
                moveTo(10.6f, 3.2f)
                curveTo(10.9f, 7.5f, 12.6f, 9.2f, 16.9f, 9.5f)
                curveTo(12.6f, 9.8f, 10.9f, 11.5f, 10.6f, 15.8f)
                curveTo(10.3f, 11.5f, 8.6f, 9.8f, 4.3f, 9.5f)
                curveTo(8.6f, 9.2f, 10.3f, 7.5f, 10.6f, 3.2f)
                close()
                // Mini companion twinkle
                moveTo(17.8f, 13.4f)
                curveTo(18.0f, 15.5f, 18.8f, 16.3f, 20.9f, 16.5f)
                curveTo(18.8f, 16.7f, 18.0f, 17.5f, 17.8f, 19.6f)
                curveTo(17.6f, 17.5f, 16.8f, 16.7f, 14.7f, 16.5f)
                curveTo(16.8f, 16.3f, 17.6f, 15.5f, 17.8f, 13.4f)
                close()
            }
        }
    }

    /** Solid optically balanced crescent moon. */
    val Moon: ImageVector by lazy {
        iconBuilder("Moon") {
            path(fill = ink) {
                moveTo(19.6f, 14.6f)
                arcToRelative(7.9f, 7.9f, 0f, true, true, -10.2f, -10.2f)
                arcToRelative(6.35f, 6.35f, 0f, false, false, 10.2f, 10.2f)
                close()
            }
        }
    }

    val History: ImageVector by lazy {
        iconBuilder("History") {
            path(
                stroke = ink,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.3f, 12.2f)
                arcToRelative(7.7f, 7.7f, 0f, true, false, 2.25f, -5.45f)
                lineTo(4.2f, 9.0f)
                moveTo(4.2f, 5.0f)
                verticalLineTo(9.0f)
                horizontalLineTo(8.2f)
                moveTo(12f, 8.2f)
                verticalLineTo(12.2f)
                lineTo(14.7f, 13.9f)
            }
        }
    }

    /** Sleek minimal wastebasket (rounded lid bar + clean body + two subtle slats). */
    val Trash: ImageVector by lazy {
        iconBuilder("Trash") {
            path(
                stroke = ink,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.6f, 7.2f)
                horizontalLineTo(19.4f)
                moveTo(9.2f, 7.2f)
                verticalLineTo(5.2f)
                arcToRelative(1.2f, 1.2f, 0f, false, true, 1.2f, -1.2f)
                horizontalLineTo(13.6f)
                arcToRelative(1.2f, 1.2f, 0f, false, true, 1.2f, 1.2f)
                verticalLineTo(7.2f)
                moveTo(6.8f, 7.2f)
                lineTo(7.55f, 18.4f)
                arcToRelative(1.9f, 1.9f, 0f, false, false, 1.9f, 1.75f)
                horizontalLineTo(14.55f)
                arcToRelative(1.9f, 1.9f, 0f, false, false, 1.9f, -1.75f)
                lineTo(17.2f, 7.2f)
                moveTo(10.3f, 11.2f); verticalLineTo(16.0f)
                moveTo(13.7f, 11.2f); verticalLineTo(16.0f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        iconBuilder("Refresh") {
            path(
                stroke = ink,
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(19.4f, 12.2f)
                arcToRelative(7.4f, 7.4f, 0f, true, true, -2.0f, -5.1f)
                lineTo(19.6f, 9.2f)
                moveTo(19.6f, 4.9f)
                verticalLineTo(9.2f)
                horizontalLineTo(15.3f)
            }
        }
    }

    /** Bold aerodynamic rounded lightning bolt (Settings -> 检索). */
    val Bolt: ImageVector by lazy {
        iconBuilder("Bolt") {
            path(fill = ink) {
                moveTo(13.55f, 2.8f)
                arcToRelative(0.75f, 0.75f, 0f, false, true, 0.6f, 1.15f)
                lineTo(12.8f, 10.2f)
                horizontalLineTo(17.85f)
                arcToRelative(0.9f, 0.9f, 0f, false, true, 0.72f, 1.44f)
                lineTo(10.85f, 21.15f)
                arcToRelative(0.75f, 0.75f, 0f, false, true, -1.32f, -0.64f)
                lineTo(10.85f, 13.8f)
                horizontalLineTo(6.1f)
                arcToRelative(0.9f, 0.9f, 0f, false, true, -0.71f, -1.45f)
                lineTo(12.8f, 3.12f)
                arcToRelative(0.75f, 0.75f, 0f, false, true, 0.75f, -0.32f)
                close()
            }
        }
    }

    /** Crisp balanced diagonal key (Settings -> 过盾缓存). */
    val Key: ImageVector by lazy {
        iconBuilder("Key") {
            path(
                stroke = ink,
                strokeLineWidth = 2.15f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Rounded bow circle centered at (8.2, 15.8)
                moveTo(8.2f, 11.9f)
                arcToRelative(3.9f, 3.9f, 0f, true, true, 0f, 7.8f)
                arcToRelative(3.9f, 3.9f, 0f, true, true, 0f, -7.8f)
                // Diagonal shaft
                moveTo(11.1f, 12.9f)
                lineTo(19.6f, 4.4f)
                // Two crisp rounded teeth
                moveTo(15.6f, 8.4f)
                lineTo(18.0f, 10.8f)
                moveTo(18.0f, 6.0f)
                lineTo(20.1f, 8.1f)
            }
        }
    }

    /** Clean filled circle with EvenOdd `i` cutout (Settings -> 关于). */
    val Info: ImageVector by lazy {
        iconBuilder("Info") {
            path(fill = ink, pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 3.2f)
                arcToRelative(8.8f, 8.8f, 0f, true, true, 0f, 17.6f)
                arcToRelative(8.8f, 8.8f, 0f, true, true, 0f, -17.6f)
                close()
                // Crisp dot cutout
                moveTo(12f, 7.1f)
                arcToRelative(1.25f, 1.25f, 0f, true, true, 0f, 2.5f)
                arcToRelative(1.25f, 1.25f, 0f, true, true, 0f, -2.5f)
                close()
                // Rounded stem cutout
                moveTo(10.95f, 11.4f)
                arcToRelative(1.05f, 1.05f, 0f, false, true, 2.1f, 0f)
                verticalLineTo(15.85f)
                arcToRelative(1.05f, 1.05f, 0f, false, true, -2.1f, 0f)
                close()
            }
        }
    }

    val Copy: ImageVector by lazy {
        iconBuilder("Copy") {
            path(
                stroke = ink,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9.8f, 8.8f)
                horizontalLineTo(17.6f)
                arcToRelative(2.1f, 2.1f, 0f, false, true, 2.1f, 2.1f)
                verticalLineTo(17.9f)
                arcToRelative(2.1f, 2.1f, 0f, false, true, -2.1f, 2.1f)
                horizontalLineTo(9.8f)
                arcToRelative(2.1f, 2.1f, 0f, false, true, -2.1f, -2.1f)
                verticalLineTo(10.9f)
                arcToRelative(2.1f, 2.1f, 0f, false, true, 2.1f, -2.1f)
                close()
                moveTo(6.0f, 15.2f)
                horizontalLineTo(5.9f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, -2.0f, -2.0f)
                verticalLineTo(6.0f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, 2.0f, -2.0f)
                horizontalLineTo(13.1f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, 2.0f, 2.0f)
                verticalLineTo(6.1f)
            }
        }
    }

    val Download: ImageVector by lazy {
        iconBuilder("Download") {
            path(
                stroke = ink,
                strokeLineWidth = 2.05f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 4.2f)
                verticalLineTo(14.5f)
                moveTo(7.8f, 10.6f)
                lineTo(12f, 14.8f)
                lineTo(16.2f, 10.6f)
                moveTo(5.0f, 17.6f)
                verticalLineTo(18.0f)
                arcToRelative(1.8f, 1.8f, 0f, false, false, 1.8f, 1.8f)
                horizontalLineTo(17.2f)
                arcToRelative(1.8f, 1.8f, 0f, false, false, 1.8f, -1.8f)
                verticalLineTo(17.6f)
            }
        }
    }

    val ExternalLink: ImageVector by lazy {
        iconBuilder("ExternalLink") {
            path(
                stroke = ink,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(14.2f, 4.5f)
                horizontalLineTo(19.5f)
                verticalLineTo(9.8f)
                moveTo(19.1f, 4.9f)
                lineTo(11.2f, 12.8f)
                moveTo(18.0f, 13.6f)
                verticalLineTo(17.4f)
                arcToRelative(2.1f, 2.1f, 0f, false, true, -2.1f, 2.1f)
                horizontalLineTo(6.6f)
                arcToRelative(2.1f, 2.1f, 0f, false, true, -2.1f, -2.1f)
                verticalLineTo(8.1f)
                arcToRelative(2.1f, 2.1f, 0f, false, true, 2.1f, -2.1f)
                horizontalLineTo(10.4f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        iconBuilder("Shield") {
            path(
                stroke = ink,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3.2f)
                lineTo(5.1f, 5.9f)
                arcToRelative(1.1f, 1.1f, 0f, false, false, -0.7f, 1.0f)
                verticalLineTo(11.4f)
                curveTo(4.4f, 16.0f, 7.65f, 19.5f, 12f, 20.8f)
                curveTo(16.35f, 19.5f, 19.6f, 16.0f, 19.6f, 11.4f)
                verticalLineTo(6.9f)
                arcToRelative(1.1f, 1.1f, 0f, false, false, -0.7f, -1.0f)
                close()
            }
        }
    }

    /** Crisp minimal globe sphere with balanced meridian ellipse. */
    val Globe: ImageVector by lazy {
        iconBuilder("Globe") {
            path(
                stroke = ink,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 3.5f)
                arcToRelative(8.5f, 8.5f, 0f, true, true, 0f, 17.0f)
                arcToRelative(8.5f, 8.5f, 0f, true, true, 0f, -17.0f)
                moveTo(3.8f, 12f)
                horizontalLineTo(20.2f)
                moveTo(12f, 3.5f)
                curveTo(14.7f, 6.2f, 15.8f, 9.0f, 15.8f, 12f)
                curveTo(15.8f, 15.0f, 14.7f, 17.8f, 12f, 20.5f)
                curveTo(9.3f, 17.8f, 8.2f, 15.0f, 8.2f, 12f)
                curveTo(8.2f, 9.0f, 9.3f, 6.2f, 12f, 3.5f)
                close()
            }
        }
    }

    /**
     * Unmistakable sleek private fedora + shaded sunglasses silhouette
     * (replaces the old outline shape that looked like a tiny car with headlights).
     */
    val Incognito: ImageVector by lazy {
        iconBuilder("Incognito") {
            // Sweeping fedora crown + gently tilted top crease
            path(fill = ink) {
                moveTo(5.6f, 10.6f)
                lineTo(7.45f, 5.25f)
                arcToRelative(1.9f, 1.9f, 0f, false, true, 2.25f, -1.2f)
                lineTo(11.35f, 4.45f)
                arcToRelative(2.6f, 2.6f, 0f, false, false, 1.3f, 0f)
                lineTo(14.3f, 4.05f)
                arcToRelative(1.9f, 1.9f, 0f, false, true, 2.25f, 1.2f)
                lineTo(18.4f, 10.6f)
                close()
            }
            // Wide sleek brim pill
            path(stroke = ink, strokeLineWidth = 2.15f, strokeLineCap = StrokeCap.Round) {
                moveTo(3.2f, 11.4f)
                horizontalLineTo(20.8f)
            }
            // Two solid sunglasses lenses bridged cleanly beneath the brim
            path(fill = ink) {
                // Left lens
                moveTo(7.9f, 13.7f)
                arcToRelative(2.85f, 2.85f, 0f, true, true, 0f, 5.7f)
                arcToRelative(2.85f, 2.85f, 0f, true, true, 0f, -5.7f)
                close()
                // Right lens
                moveTo(16.1f, 13.7f)
                arcToRelative(2.85f, 2.85f, 0f, true, true, 0f, 5.7f)
                arcToRelative(2.85f, 2.85f, 0f, true, true, 0f, -5.7f)
                close()
                // Clean thick nose bridge bar
                moveTo(10.1f, 15.1f)
                horizontalLineTo(13.9f)
                verticalLineTo(16.8f)
                horizontalLineTo(10.1f)
                close()
            }
        }
    }

    val SpeedTest: ImageVector by lazy {
        iconBuilder("SpeedTest") {
            path(
                stroke = ink,
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4.8f, 17.4f)
                arcToRelative(8.3f, 8.3f, 0f, true, true, 14.4f, 0f)
                moveTo(12f, 13.5f)
                lineTo(16.1f, 9.0f)
            }
            path(fill = ink) {
                moveTo(12f, 12.1f)
                arcToRelative(1.6f, 1.6f, 0f, true, true, 0f, 3.2f)
                arcToRelative(1.6f, 1.6f, 0f, true, true, 0f, -3.2f)
            }
        }
    }
}
