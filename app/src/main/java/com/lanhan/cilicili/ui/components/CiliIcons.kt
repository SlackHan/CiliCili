package com.lanhan.cilicili.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight crisp stroke-based vector icons (24×24 viewport) to keep APK lean
 * without pulling the full `material-icons-extended` dependency.
 */
object CiliIcons {
    private val ink = SolidColor(Color.Black)

    private fun strokeIcon(
        name: String,
        strokeWidth: Float = 2f,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            path(stroke = ink, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                moveTo(11f, 4f)
                arcToRelative(7f, 7f, 0f, true, true, 0f, 14f)
                arcToRelative(7f, 7f, 0f, true, true, 0f, -14f)
            }
            path(stroke = ink, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                moveTo(16.2f, 16.2f)
                lineTo(20.5f, 20.5f)
            }
        }
    }

    val Nodes: ImageVector by lazy {
        strokeIcon("Nodes") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f)
                lineTo(20f, 7.5f)
                verticalLineTo(16.5f)
                lineTo(12f, 21f)
                lineTo(4f, 16.5f)
                verticalLineTo(7.5f)
                close()
                moveTo(12f, 12f)
                lineTo(20f, 7.5f)
                moveTo(12f, 12f)
                verticalLineTo(21f)
                moveTo(12f, 12f)
                lineTo(4f, 7.5f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 8.8f)
                arcToRelative(3.2f, 3.2f, 0f, true, true, 0f, 6.4f)
                arcToRelative(3.2f, 3.2f, 0f, true, true, 0f, -6.4f)
            }
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(19.4f, 15f)
                lineTo(21f, 13.5f)
                verticalLineTo(10.5f)
                lineTo(19.4f, 9f)
                lineTo(19.9f, 6.8f)
                lineTo(17.7f, 4.6f)
                lineTo(15.5f, 5.1f)
                lineTo(14f, 3.5f)
                horizontalLineTo(10f)
                lineTo(8.5f, 5.1f)
                lineTo(6.3f, 4.6f)
                lineTo(4.1f, 6.8f)
                lineTo(4.6f, 9f)
                lineTo(3f, 10.5f)
                verticalLineTo(13.5f)
                lineTo(4.6f, 15f)
                lineTo(4.1f, 17.2f)
                lineTo(6.3f, 19.4f)
                lineTo(8.5f, 18.9f)
                lineTo(10f, 20.5f)
                horizontalLineTo(14f)
                lineTo(15.5f, 18.9f)
                lineTo(17.7f, 19.4f)
                lineTo(19.9f, 17.2f)
                close()
            }
        }
    }

    val Bookmark: ImageVector by lazy {
        ImageVector.Builder("Bookmark", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = ink) {
                moveTo(6f, 4f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                horizontalLineToRelative(8f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
                verticalLineToRelative(17f)
                lineToRelative(-6f, -3.6f)
                lineTo(6f, 21f)
                close()
            }
        }.build()
    }

    val BookmarkOutline: ImageVector by lazy {
        strokeIcon("BookmarkOutline") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6.5f, 4.5f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                horizontalLineToRelative(7f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
                verticalLineToRelative(16f)
                lineToRelative(-5.5f, -3.4f)
                lineTo(6.5f, 20.5f)
                close()
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            path(stroke = ink, strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 12.5f)
                lineTo(9.8f, 17.3f)
                lineTo(19f, 7.2f)
            }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            path(stroke = ink, strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
                moveTo(6.5f, 6.5f)
                lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f)
                lineTo(6.5f, 17.5f)
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        strokeIcon("ArrowBack") {
            path(stroke = ink, strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(15f, 5.5f)
                lineTo(8.5f, 12f)
                lineTo(15f, 18.5f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight") {
            path(stroke = ink, strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9.5f, 6f)
                lineTo(15.5f, 12f)
                lineTo(9.5f, 18f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus") {
            path(stroke = ink, strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 5.5f)
                verticalLineTo(18.5f)
                moveTo(5.5f, 12f)
                horizontalLineTo(18.5f)
            }
        }
    }

    val MoreVert: ImageVector by lazy {
        ImageVector.Builder("MoreVert", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = ink) {
                moveTo(12f, 5.2f)
                arcToRelative(1.6f, 1.6f, 0f, true, true, 0f, 3.2f)
                arcToRelative(1.6f, 1.6f, 0f, true, true, 0f, -3.2f)
                moveTo(12f, 10.4f)
                arcToRelative(1.6f, 1.6f, 0f, true, true, 0f, 3.2f)
                arcToRelative(1.6f, 1.6f, 0f, true, true, 0f, -3.2f)
                moveTo(12f, 15.6f)
                arcToRelative(1.6f, 1.6f, 0f, true, true, 0f, 3.2f)
                arcToRelative(1.6f, 1.6f, 0f, true, true, 0f, -3.2f)
            }
        }.build()
    }

    val Sort: ImageVector by lazy {
        strokeIcon("Sort") {
            path(stroke = ink, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                moveTo(4f, 7f)
                horizontalLineTo(16f)
                moveTo(4f, 12f)
                horizontalLineTo(12f)
                moveTo(4f, 17f)
                horizontalLineTo(8f)
                moveTo(18f, 6f)
                verticalLineTo(18f)
                moveTo(15.5f, 15.5f)
                lineTo(18f, 18f)
                lineTo(20.5f, 15.5f)
            }
        }
    }

    val Filter: ImageVector by lazy {
        strokeIcon("Filter") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 5.5f)
                horizontalLineTo(20f)
                lineTo(14f, 12.5f)
                verticalLineTo(18.5f)
                lineTo(10f, 16.5f)
                verticalLineTo(12.5f)
                close()
            }
        }
    }

    val Palette: ImageVector by lazy {
        strokeIcon("Palette") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f)
                arcToRelative(9f, 9f, 0f, true, false, 0f, 18f)
                arcToRelative(2f, 2f, 0f, false, false, 2f, -2f)
                curveToRelative(0f, -0.55f, -0.22f, -1.05f, -0.59f, -1.41f)
                arcToRelative(2f, 2f, 0f, false, true, 1.41f, -3.41f)
                horizontalLineTo(17f)
                arcToRelative(4f, 4f, 0f, false, false, 4f, -4f)
                curveToRelative(0f, -4f, -4f, -7.18f, -9f, -7.18f)
                close()
            }
            path(fill = ink) {
                moveTo(8f, 10.5f); arcToRelative(1.2f, 1.2f, 0f, true, true, 0f, 2.4f); arcToRelative(1.2f, 1.2f, 0f, true, true, 0f, -2.4f)
                moveTo(11f, 7f); arcToRelative(1.2f, 1.2f, 0f, true, true, 0f, 2.4f); arcToRelative(1.2f, 1.2f, 0f, true, true, 0f, -2.4f)
                moveTo(15.5f, 8f); arcToRelative(1.2f, 1.2f, 0f, true, true, 0f, 2.4f); arcToRelative(1.2f, 1.2f, 0f, true, true, 0f, -2.4f)
            }
        }
    }

    val Sparkle: ImageVector by lazy {
        strokeIcon("Sparkle") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f)
                lineTo(14.3f, 9.7f)
                lineTo(21f, 12f)
                lineTo(14.3f, 14.3f)
                lineTo(12f, 21f)
                lineTo(9.7f, 14.3f)
                lineTo(3f, 12f)
                lineTo(9.7f, 9.7f)
                close()
            }
        }
    }

    val Moon: ImageVector by lazy {
        strokeIcon("Moon") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(20f, 14.2f)
                arcToRelative(8f, 8f, 0f, true, true, -10.2f, -10.2f)
                arcToRelative(6.4f, 6.4f, 0f, false, false, 10.2f, 10.2f)
                close()
            }
        }
    }

    val History: ImageVector by lazy {
        strokeIcon("History") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 12f)
                arcToRelative(8f, 8f, 0f, true, false, 2.35f, -5.65f)
                lineTo(4f, 8.7f)
                moveTo(4f, 4.5f)
                verticalLineTo(8.7f)
                horizontalLineTo(8.2f)
                moveTo(12f, 8f)
                verticalLineTo(12.2f)
                lineTo(14.8f, 14f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("Trash") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4.5f, 7f)
                horizontalLineTo(19.5f)
                moveTo(9f, 7f)
                verticalLineTo(5f)
                horizontalLineTo(15f)
                verticalLineTo(7f)
                moveTo(6.5f, 7f)
                lineTo(7.4f, 19.2f)
                arcToRelative(1.5f, 1.5f, 0f, false, false, 1.5f, 1.3f)
                horizontalLineTo(15.1f)
                arcToRelative(1.5f, 1.5f, 0f, false, false, 1.5f, -1.3f)
                lineTo(17.5f, 7f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(19.5f, 12f)
                arcToRelative(7.5f, 7.5f, 0f, true, true, -2.2f, -5.3f)
                lineTo(19.8f, 9.2f)
                moveTo(19.8f, 4.5f)
                verticalLineTo(9.2f)
                horizontalLineTo(15.1f)
            }
        }
    }

    val Bolt: ImageVector by lazy {
        strokeIcon("Bolt") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(13f, 2.5f)
                lineTo(5f, 13.5f)
                horizontalLineTo(11.5f)
                lineTo(10.5f, 21.5f)
                lineTo(19f, 10.5f)
                horizontalLineTo(12.5f)
                close()
            }
        }
    }

    val Key: ImageVector by lazy {
        strokeIcon("Key") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 11f)
                arcToRelative(4f, 4f, 0f, true, true, 0f, 8f)
                arcToRelative(4f, 4f, 0f, true, true, 0f, -8f)
                moveTo(12f, 12f)
                lineTo(19.5f, 4.5f)
                moveTo(16.5f, 7.5f)
                lineTo(19f, 10f)
                moveTo(18.5f, 5.5f)
                lineTo(20.5f, 7.5f)
            }
        }
    }

    val Info: ImageVector by lazy {
        strokeIcon("Info") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 3f)
                arcToRelative(9f, 9f, 0f, true, true, 0f, 18f)
                arcToRelative(9f, 9f, 0f, true, true, 0f, -18f)
                moveTo(12f, 11f)
                verticalLineTo(16.5f)
            }
            path(fill = ink) {
                moveTo(12f, 7.2f)
                arcToRelative(1.1f, 1.1f, 0f, true, true, 0f, 2.2f)
                arcToRelative(1.1f, 1.1f, 0f, true, true, 0f, -2.2f)
            }
        }
    }

    val Copy: ImageVector by lazy {
        strokeIcon("Copy") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9.5f, 8.5f)
                horizontalLineTo(18f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, 1.8f, 1.8f)
                verticalLineTo(18.8f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, -1.8f, 1.8f)
                horizontalLineTo(9.5f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, -1.8f, -1.8f)
                verticalLineTo(10.3f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, 1.8f, -1.8f)
                close()
                moveTo(6f, 15.5f)
                horizontalLineTo(5.5f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, -1.8f, -1.8f)
                verticalLineTo(5.2f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, 1.8f, -1.8f)
                horizontalLineTo(14f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, 1.8f, 1.8f)
                verticalLineTo(5.8f)
            }
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download") {
            path(stroke = ink, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 4f)
                verticalLineTo(15f)
                moveTo(7.5f, 10.5f)
                lineTo(12f, 15f)
                lineTo(16.5f, 10.5f)
                moveTo(5f, 19.5f)
                horizontalLineTo(19f)
            }
        }
    }

    val ExternalLink: ImageVector by lazy {
        strokeIcon("ExternalLink") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(14f, 4.5f)
                horizontalLineTo(19.5f)
                verticalLineTo(10f)
                moveTo(19.2f, 4.8f)
                lineTo(11f, 13f)
                moveTo(18f, 13.5f)
                verticalLineTo(18f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, -1.8f, 1.8f)
                horizontalLineTo(6f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, -1.8f, -1.8f)
                verticalLineTo(7.8f)
                arcToRelative(1.8f, 1.8f, 0f, false, true, 1.8f, -1.8f)
                horizontalLineTo(10.5f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        strokeIcon("Shield") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f)
                lineTo(4.5f, 6.2f)
                verticalLineTo(11.6f)
                curveToRelative(0f, 4.7f, 3.2f, 8.2f, 7.5f, 9.4f)
                curveToRelative(4.3f, -1.2f, 7.5f, -4.7f, 7.5f, -9.4f)
                verticalLineTo(6.2f)
                close()
            }
        }
    }

    val Globe: ImageVector by lazy {
        strokeIcon("Globe") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 3f)
                arcToRelative(9f, 9f, 0f, true, true, 0f, 18f)
                arcToRelative(9f, 9f, 0f, true, true, 0f, -18f)
                moveTo(3.5f, 12f)
                horizontalLineTo(20.5f)
                moveTo(12f, 3f)
                curveToRelative(2.8f, 2.7f, 4.2f, 5.7f, 4.2f, 9f)
                curveToRelative(0f, 3.3f, -1.4f, 6.3f, -4.2f, 9f)
                curveToRelative(-2.8f, -2.7f, -4.2f, -5.7f, -4.2f, -9f)
                curveToRelative(0f, -3.3f, 1.4f, -6.3f, 4.2f, -9f)
                close()
            }
        }
    }

    val Incognito: ImageVector by lazy {
        strokeIcon("Incognito") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3.5f, 11.5f)
                horizontalLineTo(20.5f)
                moveTo(6f, 11.5f)
                lineTo(7.5f, 5.8f)
                arcToRelative(1.5f, 1.5f, 0f, false, true, 1.4f, -1.1f)
                horizontalLineTo(15.1f)
                arcToRelative(1.5f, 1.5f, 0f, false, true, 1.4f, 1.1f)
                lineTo(18f, 11.5f)
                moveTo(8f, 14.5f)
                arcToRelative(2.5f, 2.5f, 0f, true, true, 0f, 5f)
                arcToRelative(2.5f, 2.5f, 0f, true, true, 0f, -5f)
                moveTo(16f, 14.5f)
                arcToRelative(2.5f, 2.5f, 0f, true, true, 0f, 5f)
                arcToRelative(2.5f, 2.5f, 0f, true, true, 0f, -5f)
                moveTo(10.5f, 16.5f)
                horizontalLineTo(13.5f)
            }
        }
    }

    val SpeedTest: ImageVector by lazy {
        strokeIcon("SpeedTest") {
            path(stroke = ink, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4.6f, 17.5f)
                arcToRelative(8.5f, 8.5f, 0f, true, true, 14.8f, 0f)
                moveTo(12f, 13.5f)
                lineTo(16.2f, 8.8f)
            }
            path(fill = ink) {
                moveTo(12f, 12.2f)
                arcToRelative(1.5f, 1.5f, 0f, true, true, 0f, 3f)
                arcToRelative(1.5f, 1.5f, 0f, true, true, 0f, -3f)
            }
        }
    }
}
