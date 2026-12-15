package com.microide.app.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Pure KMP 24dp Lucide-inspired stroke vector icons for Obsidian Studio.
 * Zero extra Gradle dependencies; compiles identically on Android and iOS.
 */
object ObsidianIcons {

    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()

    private val stroke = SolidColor(Color.Black)

    val Home: ImageVector by lazy {
        icon("Home") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 10.5f)
                lineTo(12f, 3f)
                lineTo(21f, 10.5f)
                moveTo(5f, 9.5f)
                verticalLineTo(20f)
                horizontalLineTo(19f)
                verticalLineTo(9.5f)
            }
        }
    }

    val Code: ImageVector by lazy {
        icon("Code") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(16f, 18f)
                lineTo(22f, 12f)
                lineTo(16f, 6f)
                moveTo(8f, 6f)
                lineTo(2f, 12f)
                lineTo(8f, 18f)
            }
        }
    }

    val Bolt: ImageVector by lazy {
        icon("Bolt") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(13f, 2f)
                lineTo(3f, 14f)
                horizontalLineTo(12f)
                lineTo(11f, 22f)
                lineTo(21f, 10f)
                horizontalLineTo(12f)
                close()
            }
        }
    }

    val Terminal: ImageVector by lazy {
        icon("Terminal") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 17f)
                lineTo(10f, 11f)
                lineTo(4f, 5f)
                moveTo(12f, 19f)
                horizontalLineTo(20f)
            }
        }
    }

    val Chip: ImageVector by lazy {
        icon("Chip") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(7f, 6f)
                horizontalLineTo(17f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
                verticalLineTo(17f)
                arcToRelative(1f, 1f, 0f, false, true, -1f, 1f)
                horizontalLineTo(7f)
                arcToRelative(1f, 1f, 0f, false, true, -1f, -1f)
                verticalLineTo(7f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
                close()
                moveTo(9f, 2f); verticalLineTo(6f)
                moveTo(15f, 2f); verticalLineTo(6f)
                moveTo(9f, 18f); verticalLineTo(22f)
                moveTo(15f, 18f); verticalLineTo(22f)
                moveTo(2f, 9f); horizontalLineTo(6f)
                moveTo(2f, 15f); horizontalLineTo(6f)
                moveTo(18f, 9f); horizontalLineTo(22f)
                moveTo(18f, 15f); horizontalLineTo(22f)
            }
        }
    }

    val Folder: ImageVector by lazy {
        icon("Folder") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 7f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                horizontalLineTo(9f)
                lineTo(11f, 7f)
                horizontalLineTo(19f)
                arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
                verticalLineTo(17f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                close()
            }
        }
    }

    val Sun: ImageVector by lazy {
        icon("Sun") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 8f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, 8f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, -8f)
                moveTo(12f, 2f); verticalLineTo(4f)
                moveTo(12f, 20f); verticalLineTo(22f)
                moveTo(4.93f, 4.93f); lineTo(6.34f, 6.34f)
                moveTo(17.66f, 17.66f); lineTo(19.07f, 19.07f)
                moveTo(2f, 12f); horizontalLineTo(4f)
                moveTo(20f, 12f); horizontalLineTo(22f)
                moveTo(4.93f, 19.07f); lineTo(6.34f, 17.66f)
                moveTo(17.66f, 6.34f); lineTo(19.07f, 4.93f)
            }
        }
    }

    val Moon: ImageVector by lazy {
        icon("Moon") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(21f, 12.79f)
                arcTo(9f, 9f, 0f, true, true, 11.21f, 3f)
                arcTo(7f, 7f, 0f, false, false, 21f, 12.79f)
                close()
            }
        }
    }

    val Usb: ImageVector by lazy {
        icon("Usb") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 20f)
                verticalLineTo(4f)
                moveTo(9f, 7f)
                lineTo(12f, 4f)
                lineTo(15f, 7f)
                moveTo(12f, 14f)
                lineTo(7f, 11f)
                verticalLineTo(9f)
                moveTo(12f, 12f)
                lineTo(17f, 9f)
                verticalLineTo(7f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        icon("Shield") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 22f)
                curveTo(12f, 22f, 20f, 18f, 20f, 12f)
                verticalLineTo(5f)
                lineTo(12f, 2f)
                lineTo(4f, 5f)
                verticalLineTo(12f)
                curveTo(4f, 18f, 12f, 22f, 12f, 22f)
                close()
                moveTo(9f, 12f)
                lineTo(11f, 14f)
                lineTo(15f, 10f)
            }
        }
    }

    val Play: ImageVector by lazy {
        icon("Play") {
            path(fill = stroke) {
                moveTo(6f, 4f)
                lineTo(20f, 12f)
                lineTo(6f, 20f)
                close()
            }
        }
    }

    val Back: ImageVector by lazy {
        icon("Back") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(15f, 18f)
                lineTo(9f, 12f)
                lineTo(15f, 6f)
            }
        }
    }

    val User: ImageVector by lazy {
        icon("User") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 4f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, 8f)
                arcToRelative(4f, 4f, 0f, true, false, 0f, -8f)
                moveTo(4f, 20f)
                curveTo(4f, 16.5f, 7.5f, 14f, 12f, 14f)
                curveTo(16.5f, 14f, 20f, 16.5f, 20f, 20f)
            }
        }
    }

    val Edit: ImageVector by lazy {
        icon("Edit") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(17f, 3f)
                arcToRelative(2.83f, 2.83f, 0f, true, true, 4f, 4f)
                lineTo(7.5f, 20.5f)
                lineTo(2f, 22f)
                lineTo(3.5f, 16.5f)
                close()
            }
        }
    }

    val Rename: ImageVector by lazy {
        icon("Rename") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 20f)
                horizontalLineTo(21f)
                moveTo(16.5f, 3.5f)
                arcToRelative(2.12f, 2.12f, 0f, false, true, 3f, 3f)
                lineTo(7f, 19f)
                lineTo(3f, 20f)
                lineTo(4f, 16f)
                close()
            }
        }
    }

    val Delete: ImageVector by lazy {
        icon("Delete") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 6f)
                horizontalLineTo(21f)
                moveTo(8f, 6f)
                verticalLineTo(4f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
                horizontalLineTo(15f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
                verticalLineTo(6f)
                moveTo(19f, 6f)
                lineTo(18f, 20f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(8f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                lineTo(5f, 6f)
                moveTo(10f, 11f); verticalLineTo(17f)
                moveTo(14f, 11f); verticalLineTo(17f)
            }
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(18f, 6f); lineTo(6f, 18f)
                moveTo(6f, 6f); lineTo(18f, 18f)
            }
        }
    }

    val Archive: ImageVector by lazy {
        icon("Archive") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(21f, 15f)
                verticalLineTo(19f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
                horizontalLineTo(5f)
                arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
                verticalLineTo(15f)
                moveTo(7f, 10f)
                lineTo(12f, 15f)
                lineTo(17f, 10f)
                moveTo(12f, 15f)
                verticalLineTo(3f)
            }
        }
    }

    val Sync: ImageVector by lazy {
        icon("Sync") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(21f, 12f)
                arcToRelative(9f, 9f, 0f, false, false, -15.5f, -6.3f)
                lineTo(3f, 8f)
                moveTo(3f, 3f); verticalLineTo(8f); horizontalLineTo(8f)
                moveTo(3f, 12f)
                arcToRelative(9f, 9f, 0f, false, false, 15.5f, 6.3f)
                lineTo(21f, 16f)
                moveTo(21f, 21f); verticalLineTo(16f); horizontalLineTo(16f)
            }
        }
    }

    val Eye: ImageVector by lazy {
        icon("Eye") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(2f, 12f)
                curveTo(5f, 6.5f, 19f, 6.5f, 22f, 12f)
                curveTo(19f, 17.5f, 5f, 17.5f, 2f, 12f)
                close()
                moveTo(12f, 9f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, 6f)
                arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
            }
        }
    }

    val EyeOff: ImageVector by lazy {
        icon("EyeOff") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 3f); lineTo(21f, 21f)
                moveTo(10.6f, 10.6f)
                arcToRelative(2f, 2f, 0f, false, false, 2.8f, 2.8f)
                moveTo(9.9f, 5.2f)
                curveTo(10.6f, 5.1f, 11.3f, 5f, 12f, 5f)
                curveTo(16.5f, 5f, 20.1f, 8f, 22f, 12f)
                curveTo(21.2f, 13.7f, 20f, 15.2f, 18.5f, 16.3f)
                moveTo(6.2f, 6.2f)
                curveTo(4.2f, 7.6f, 2.8f, 9.6f, 2f, 12f)
                curveTo(3.9f, 16f, 7.5f, 19f, 12f, 19f)
                curveTo(13.5f, 19f, 14.9f, 18.7f, 16.2f, 18.1f)
            }
        }
    }
}
