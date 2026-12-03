package com.playlite.player.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Ultra-lightweight inline Material vector icons.
 * Avoids pulling in material-icons-extended (~10MB) to keep PlayLite tiny and fast.
 */
object PlayLiteIcons {

    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }

    private val fill = SolidColor(Color.Black)

    val VideoLibrary: ImageVector by lazy {
        icon("VideoLibrary") {
            path(fill = fill) {
                moveTo(4f, 6f); horizontalLineTo(2f); verticalLineTo(20f)
                curveTo(2f, 21.1f, 2.9f, 22f, 4f, 22f); horizontalLineTo(18f); verticalLineTo(20f)
                horizontalLineTo(4f); verticalLineTo(6f); close()
                moveTo(20f, 2f); horizontalLineTo(8f)
                curveTo(6.9f, 2f, 6f, 2.9f, 6f, 4f); verticalLineTo(16f)
                curveTo(6f, 17.1f, 6.9f, 18f, 8f, 18f); horizontalLineTo(20f)
                curveTo(21.1f, 18f, 22f, 17.1f, 22f, 16f); verticalLineTo(4f)
                curveTo(22f, 2.9f, 21.1f, 2f, 20f, 2f); close()
                moveTo(12f, 14.5f); verticalLineTo(5.5f); lineTo(18f, 10f); lineTo(12f, 14.5f); close()
            }
        }
    }

    val MusicNote: ImageVector by lazy {
        icon("MusicNote") {
            path(fill = fill) {
                moveTo(12f, 3f); verticalLineTo(13.55f)
                curveTo(11.41f, 13.21f, 10.73f, 13f, 10f, 13f)
                curveTo(7.79f, 13f, 6f, 14.79f, 6f, 17f)
                reflectiveCurveTo(7.79f, 21f, 10f, 21f)
                reflectiveCurveTo(14f, 19.21f, 14f, 17f)
                verticalLineTo(7f); horizontalLineTo(18f); verticalLineTo(3f); horizontalLineTo(12f); close()
            }
        }
    }

    val Folder: ImageVector by lazy {
        icon("Folder") {
            path(fill = fill) {
                moveTo(10f, 4f); horizontalLineTo(4f)
                curveTo(2.9f, 4f, 2.01f, 4.9f, 2.01f, 6f); lineTo(2f, 18f)
                curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f); horizontalLineTo(20f)
                curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f); verticalLineTo(8f)
                curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f); horizontalLineTo(12f); lineTo(10f, 4f); close()
            }
        }
    }

    val FolderOpen: ImageVector by lazy {
        icon("FolderOpen") {
            path(fill = fill) {
                moveTo(20f, 6f); horizontalLineTo(12f); lineTo(10f, 4f); horizontalLineTo(4f)
                curveTo(2.9f, 4f, 2.01f, 4.9f, 2.01f, 6f); lineTo(2f, 18f)
                curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f); horizontalLineTo(20f)
                curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f); verticalLineTo(8f)
                curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f); close()
                moveTo(20f, 18f); horizontalLineTo(4f); verticalLineTo(8f); horizontalLineTo(20f); verticalLineTo(18f); close()
            }
        }
    }

    val Play: ImageVector by lazy {
        icon("Play") {
            path(fill = fill) {
                moveTo(8f, 5f); verticalLineTo(19f); lineTo(19f, 12f); close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        icon("Pause") {
            path(fill = fill) {
                moveTo(6f, 19f); horizontalLineTo(10f); verticalLineTo(5f); horizontalLineTo(6f); verticalLineTo(19f); close()
                moveTo(14f, 5f); verticalLineTo(19f); horizontalLineTo(18f); verticalLineTo(5f); horizontalLineTo(14f); close()
            }
        }
    }

    val SkipNext: ImageVector by lazy {
        icon("SkipNext") {
            path(fill = fill) {
                moveTo(6f, 18f); lineTo(14.5f, 12f); lineTo(6f, 6f); verticalLineTo(18f); close()
                moveTo(16f, 6f); verticalLineTo(18f); horizontalLineTo(18f); verticalLineTo(6f); horizontalLineTo(16f); close()
            }
        }
    }

    val SkipPrevious: ImageVector by lazy {
        icon("SkipPrevious") {
            path(fill = fill) {
                moveTo(6f, 6f); horizontalLineTo(8f); verticalLineTo(18f); horizontalLineTo(6f); close()
                moveTo(9.5f, 12f); lineTo(18f, 18f); verticalLineTo(6f); close()
            }
        }
    }

    val Replay10: ImageVector by lazy {
        icon("Replay10") {
            path(fill = fill) {
                moveTo(12f, 5f); verticalLineTo(1f); lineTo(7f, 6f); lineTo(12f, 11f); verticalLineTo(7f)
                curveTo(15.31f, 7f, 18f, 9.69f, 18f, 13f)
                reflectiveCurveTo(15.31f, 19f, 12f, 19f)
                reflectiveCurveTo(6f, 16.31f, 6f, 13f)
                horizontalLineTo(4f)
                curveTo(4f, 17.42f, 7.58f, 21f, 12f, 21f)
                reflectiveCurveTo(20f, 17.42f, 20f, 13f)
                reflectiveCurveTo(16.42f, 5f, 12f, 5f); close()
            }
        }
    }

    val Forward10: ImageVector by lazy {
        icon("Forward10") {
            path(fill = fill) {
                moveTo(12f, 5f); verticalLineTo(1f); lineTo(17f, 6f); lineTo(12f, 11f); verticalLineTo(7f)
                curveTo(8.69f, 7f, 6f, 9.69f, 6f, 13f)
                reflectiveCurveTo(8.69f, 19f, 12f, 19f)
                reflectiveCurveTo(18f, 16.31f, 18f, 13f)
                horizontalLineTo(20f)
                curveTo(20f, 17.42f, 16.42f, 21f, 12f, 21f)
                reflectiveCurveTo(4f, 17.42f, 4f, 13f)
                reflectiveCurveTo(7.58f, 5f, 12f, 5f); close()
            }
        }
    }

    val Shuffle: ImageVector by lazy {
        icon("Shuffle") {
            path(fill = fill) {
                moveTo(10.59f, 9.17f); lineTo(5.41f, 4f); lineTo(4f, 5.41f); lineTo(9.17f, 10.58f); lineTo(10.59f, 9.17f); close()
                moveTo(14.5f, 4f); lineTo(16.54f, 6.04f); lineTo(4f, 18.59f); lineTo(5.41f, 20f); lineTo(17.96f, 7.46f); lineTo(20f, 9.5f); verticalLineTo(4f); horizontalLineTo(14.5f); close()
                moveTo(14.83f, 13.41f); lineTo(13.42f, 14.82f); lineTo(16.55f, 17.95f); lineTo(14.5f, 20f); horizontalLineTo(20f); verticalLineTo(14.5f); lineTo(17.96f, 16.54f); lineTo(14.83f, 13.41f); close()
            }
        }
    }

    val Repeat: ImageVector by lazy {
        icon("Repeat") {
            path(fill = fill) {
                moveTo(7f, 7f); horizontalLineTo(17f); verticalLineTo(10f); lineTo(21f, 6f); lineTo(17f, 2f); verticalLineTo(5f)
                horizontalLineTo(5f); verticalLineTo(11f); horizontalLineTo(7f); verticalLineTo(7f); close()
                moveTo(17f, 17f); horizontalLineTo(7f); verticalLineTo(14f); lineTo(3f, 18f); lineTo(7f, 22f); verticalLineTo(19f)
                horizontalLineTo(19f); verticalLineTo(13f); horizontalLineTo(17f); verticalLineTo(17f); close()
            }
        }
    }

    val RepeatOne: ImageVector by lazy {
        icon("RepeatOne") {
            path(fill = fill) {
                moveTo(7f, 7f); horizontalLineTo(17f); verticalLineTo(10f); lineTo(21f, 6f); lineTo(17f, 2f); verticalLineTo(5f)
                horizontalLineTo(5f); verticalLineTo(11f); horizontalLineTo(7f); verticalLineTo(7f); close()
                moveTo(17f, 17f); horizontalLineTo(7f); verticalLineTo(14f); lineTo(3f, 18f); lineTo(7f, 22f); verticalLineTo(19f)
                horizontalLineTo(19f); verticalLineTo(13f); horizontalLineTo(17f); verticalLineTo(17f); close()
                moveTo(13f, 15f); verticalLineTo(9f); horizontalLineTo(12f); lineTo(10f, 10f); verticalLineTo(11f); horizontalLineTo(11.5f); verticalLineTo(15f); horizontalLineTo(13f); close()
            }
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            path(fill = fill) {
                moveTo(15.5f, 14f); horizontalLineTo(14.71f); lineTo(14.43f, 13.73f)
                curveTo(15.41f, 12.59f, 16f, 11.11f, 16f, 9.5f)
                curveTo(16f, 5.91f, 13.09f, 3f, 9.5f, 3f)
                reflectiveCurveTo(3f, 5.91f, 3f, 9.5f)
                reflectiveCurveTo(5.91f, 16f, 9.5f, 16f)
                curveTo(11.11f, 16f, 12.59f, 15.41f, 13.73f, 14.43f)
                lineTo(14f, 14.71f); verticalLineTo(15.5f); lineTo(19f, 20.49f); lineTo(20.49f, 19f); lineTo(15.5f, 14f); close()
                moveTo(9.5f, 14f); curveTo(7.01f, 14f, 5f, 11.99f, 5f, 9.5f)
                reflectiveCurveTo(7.01f, 5f, 9.5f, 5f)
                reflectiveCurveTo(14f, 7.01f, 14f, 9.5f)
                reflectiveCurveTo(11.99f, 14f, 9.5f, 14f); close()
            }
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            path(fill = fill) {
                moveTo(19f, 6.41f); lineTo(17.59f, 5f); lineTo(12f, 10.59f); lineTo(6.41f, 5f); lineTo(5f, 6.41f)
                lineTo(10.59f, 12f); lineTo(5f, 17.59f); lineTo(6.41f, 19f); lineTo(12f, 13.41f); lineTo(17.59f, 19f)
                lineTo(19f, 17.59f); lineTo(13.41f, 12f); close()
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        icon("ArrowBack") {
            path(fill = fill) {
                moveTo(20f, 11f); horizontalLineTo(7.83f); lineTo(13.42f, 5.41f); lineTo(12f, 4f); lineTo(4f, 12f)
                lineTo(12f, 20f); lineTo(13.41f, 18.59f); lineTo(7.83f, 13f); horizontalLineTo(20f); verticalLineTo(11f); close()
            }
        }
    }

    val Refresh: ImageVector by lazy {
        icon("Refresh") {
            path(fill = fill) {
                moveTo(17.65f, 6.35f)
                curveTo(16.2f, 4.9f, 14.21f, 4f, 12f, 4f)
                curveTo(7.58f, 4f, 4.01f, 7.58f, 4.01f, 12f)
                reflectiveCurveTo(7.58f, 20f, 12f, 20f)
                curveTo(15.73f, 20f, 18.84f, 17.45f, 19.73f, 14f)
                horizontalLineTo(17.65f)
                curveTo(16.83f, 16.33f, 14.61f, 18f, 12f, 18f)
                curveTo(8.69f, 18f, 6f, 15.31f, 6f, 12f)
                reflectiveCurveTo(8.69f, 6f, 12f, 6f)
                curveTo(13.66f, 6f, 15.14f, 6.69f, 16.22f, 7.78f)
                lineTo(13f, 11f); horizontalLineTo(20f); verticalLineTo(4f); lineTo(17.65f, 6.35f); close()
            }
        }
    }

    val Headphones: ImageVector by lazy {
        icon("Headphones") {
            path(fill = fill) {
                moveTo(12f, 3f)
                curveTo(7.03f, 3f, 3f, 7.03f, 3f, 12f); verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f); horizontalLineTo(9f); verticalLineTo(13f); horizontalLineTo(5f); verticalLineTo(12f)
                curveTo(5f, 8.13f, 8.13f, 5f, 12f, 5f)
                reflectiveCurveTo(19f, 8.13f, 19f, 12f); verticalLineTo(13f); horizontalLineTo(15f); verticalLineTo(21f); horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f); verticalLineTo(12f)
                curveTo(21f, 7.03f, 16.97f, 3f, 12f, 3f); close()
            }
        }
    }

    val Lock: ImageVector by lazy {
        icon("Lock") {
            path(fill = fill) {
                moveTo(18f, 8f); horizontalLineTo(17f); verticalLineTo(6f)
                curveTo(17f, 3.24f, 14.76f, 1f, 12f, 1f)
                reflectiveCurveTo(7f, 3.24f, 7f, 6f); verticalLineTo(8f); horizontalLineTo(6f)
                curveTo(4.9f, 8f, 4f, 8.9f, 4f, 10f); verticalLineTo(20f)
                curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f); horizontalLineTo(18f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); verticalLineTo(10f)
                curveTo(20f, 8.9f, 19.1f, 8f, 18f, 8f); close()
                moveTo(12f, 17f); curveTo(10.9f, 17f, 10f, 16.1f, 10f, 15f)
                reflectiveCurveTo(10.9f, 13f, 12f, 13f)
                reflectiveCurveTo(14f, 13.9f, 14f, 15f)
                reflectiveCurveTo(13.1f, 17f, 12f, 17f); close()
                moveTo(15.1f, 8f); horizontalLineTo(8.9f); verticalLineTo(6f)
                curveTo(8.9f, 4.29f, 10.29f, 2.9f, 12f, 2.9f)
                reflectiveCurveTo(15.1f, 4.29f, 15.1f, 6f); verticalLineTo(8f); close()
            }
        }
    }

    val LockOpen: ImageVector by lazy {
        icon("LockOpen") {
            path(fill = fill) {
                moveTo(12f, 17f); curveTo(13.1f, 17f, 14f, 16.1f, 14f, 15f)
                reflectiveCurveTo(13.1f, 13f, 12f, 13f)
                reflectiveCurveTo(10f, 13.9f, 10f, 15f)
                reflectiveCurveTo(10.9f, 17f, 12f, 17f); close()
                moveTo(18f, 8f); horizontalLineTo(17f); verticalLineTo(6f)
                curveTo(17f, 3.24f, 14.76f, 1f, 12f, 1f)
                reflectiveCurveTo(7f, 3.24f, 7f, 6f); horizontalLineTo(8.9f)
                curveTo(8.9f, 4.29f, 10.29f, 2.9f, 12f, 2.9f)
                reflectiveCurveTo(15.1f, 4.29f, 15.1f, 6f); verticalLineTo(8f); horizontalLineTo(6f)
                curveTo(4.9f, 8f, 4f, 8.9f, 4f, 10f); verticalLineTo(20f)
                curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f); horizontalLineTo(18f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f); verticalLineTo(10f)
                curveTo(20f, 8.9f, 19.1f, 8f, 18f, 8f); close()
                moveTo(18f, 20f); horizontalLineTo(6f); verticalLineTo(10f); horizontalLineTo(18f); verticalLineTo(20f); close()
            }
        }
    }

    val AspectRatio: ImageVector by lazy {
        icon("AspectRatio") {
            path(fill = fill) {
                moveTo(19f, 12f); horizontalLineTo(17f); verticalLineTo(15f); horizontalLineTo(14f); verticalLineTo(17f); horizontalLineTo(19f); verticalLineTo(12f); close()
                moveTo(7f, 9f); horizontalLineTo(10f); verticalLineTo(7f); horizontalLineTo(5f); verticalLineTo(12f); horizontalLineTo(7f); verticalLineTo(9f); close()
                moveTo(21f, 3f); horizontalLineTo(3f)
                curveTo(1.9f, 3f, 1f, 3.9f, 1f, 5f); verticalLineTo(19f)
                curveTo(1f, 20.1f, 1.9f, 21f, 3f, 21f); horizontalLineTo(21f)
                curveTo(22.1f, 21f, 23f, 20.1f, 23f, 19f); verticalLineTo(5f)
                curveTo(23f, 3.9f, 22.1f, 3f, 21f, 3f); close()
                moveTo(21f, 19.01f); horizontalLineTo(3f); verticalLineTo(4.99f); horizontalLineTo(21f); verticalLineTo(19.01f); close()
            }
        }
    }

    val ScreenRotation: ImageVector by lazy {
        icon("ScreenRotation") {
            path(fill = fill) {
                moveTo(16.48f, 2.52f)
                curveTo(19.75f, 4.06f, 22.09f, 7.24f, 22.45f, 11f); horizontalLineTo(23.95f)
                curveTo(23.44f, 4.84f, 18.29f, 0f, 12f, 0f); lineTo(11.34f, 0.03f); lineTo(15.15f, 3.84f); lineTo(16.48f, 2.52f); close()
                moveTo(10.23f, 1.75f)
                curveTo(9.64f, 1.16f, 8.69f, 1.16f, 8.11f, 1.75f); lineTo(1.75f, 8.11f)
                curveTo(1.16f, 8.7f, 1.16f, 9.65f, 1.75f, 10.23f); lineTo(13.76f, 22.24f)
                curveTo(14.35f, 22.83f, 15.3f, 22.83f, 15.88f, 22.24f); lineTo(22.24f, 15.88f)
                curveTo(22.83f, 15.29f, 22.83f, 14.34f, 22.24f, 13.76f); lineTo(10.23f, 1.75f); close()
                moveTo(14.83f, 21.19f); lineTo(2.81f, 9.17f); lineTo(9.17f, 2.81f); lineTo(21.19f, 14.83f); lineTo(14.83f, 21.19f); close()
                moveTo(7.52f, 21.48f)
                curveTo(4.25f, 19.94f, 1.91f, 16.76f, 1.55f, 13f); horizontalLineTo(0.05f)
                curveTo(0.56f, 19.16f, 5.71f, 24f, 12f, 24f); lineTo(12.66f, 23.97f); lineTo(8.85f, 20.16f); lineTo(7.52f, 21.48f); close()
            }
        }
    }

    val Favorite: ImageVector by lazy {
        icon("Favorite") {
            path(fill = fill) {
                moveTo(12f, 21.35f)
                lineTo(10.55f, 20.03f)
                curveTo(5.4f, 15.36f, 2f, 12.28f, 2f, 8.5f)
                curveTo(2f, 5.42f, 4.42f, 3f, 7.5f, 3f)
                curveTo(9.24f, 3f, 10.91f, 3.81f, 12f, 5.09f)
                curveTo(13.09f, 3.81f, 14.76f, 3f, 16.5f, 3f)
                curveTo(19.58f, 3f, 22f, 5.42f, 22f, 8.5f)
                curveTo(22f, 12.28f, 18.6f, 15.36f, 13.45f, 20.04f)
                lineTo(12f, 21.35f)
                close()
            }
        }
    }

    val FavoriteBorder: ImageVector by lazy {
        icon("FavoriteBorder") {
            path(fill = fill) {
                moveTo(16.5f, 3f)
                curveTo(14.76f, 3f, 13.09f, 3.81f, 12f, 5.09f)
                curveTo(10.91f, 3.81f, 9.24f, 3f, 7.5f, 3f)
                curveTo(4.42f, 3f, 2f, 5.42f, 2f, 8.5f)
                curveTo(2f, 12.28f, 5.4f, 15.36f, 10.55f, 20.04f)
                lineTo(12f, 21.35f)
                lineTo(13.45f, 20.03f)
                curveTo(18.6f, 15.36f, 22f, 12.28f, 22f, 8.5f)
                curveTo(22f, 5.42f, 19.58f, 3f, 16.5f, 3f)
                close()
                moveTo(12.1f, 18.55f)
                lineTo(12f, 18.65f)
                lineTo(11.9f, 18.55f)
                curveTo(7.14f, 14.24f, 4f, 11.39f, 4f, 8.5f)
                curveTo(4f, 6.5f, 5.5f, 5f, 7.5f, 5f)
                curveTo(9.04f, 5f, 10.54f, 5.99f, 11.07f, 7.36f)
                horizontalLineTo(12.94f)
                curveTo(13.46f, 5.99f, 14.96f, 5f, 16.5f, 5f)
                curveTo(18.5f, 5f, 20f, 6.5f, 20f, 8.5f)
                curveTo(20f, 11.39f, 16.86f, 14.24f, 12.1f, 18.55f)
                close()
            }
        }
    }

    val Equalizer: ImageVector by lazy {
        icon("Equalizer") {
            path(fill = fill) {
                moveTo(10f, 20f); horizontalLineTo(14f); verticalLineTo(4f); horizontalLineTo(10f); verticalLineTo(20f); close()
                moveTo(4f, 20f); horizontalLineTo(8f); verticalLineTo(12f); horizontalLineTo(4f); verticalLineTo(20f); close()
                moveTo(16f, 9f); verticalLineTo(20f); horizontalLineTo(20f); verticalLineTo(9f); horizontalLineTo(16f); close()
            }
        }
    }

    val Album: ImageVector by lazy {
        icon("Album") {
            path(fill = fill) {
                moveTo(12f, 2f)
                curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
                reflectiveCurveTo(6.48f, 22f, 12f, 22f)
                reflectiveCurveTo(22f, 17.52f, 22f, 12f)
                reflectiveCurveTo(17.52f, 2f, 12f, 2f); close()
                moveTo(12f, 16.5f)
                curveTo(9.51f, 16.5f, 7.5f, 14.49f, 7.5f, 12f)
                reflectiveCurveTo(9.51f, 7.5f, 12f, 7.5f)
                reflectiveCurveTo(16.5f, 9.51f, 16.5f, 12f)
                reflectiveCurveTo(14.49f, 16.5f, 12f, 16.5f); close()
                moveTo(12f, 11f)
                curveTo(11.45f, 11f, 11f, 11.45f, 11f, 12f)
                reflectiveCurveTo(11.45f, 13f, 12f, 13f)
                reflectiveCurveTo(13f, 12.55f, 13f, 12f)
                reflectiveCurveTo(12.55f, 11f, 12f, 11f); close()
            }
        }
    }

    val Tune: ImageVector by lazy {
        icon("Tune") {
            path(fill = fill) {
                moveTo(3f, 17f); verticalLineTo(19f); horizontalLineTo(9f); verticalLineTo(17f); horizontalLineTo(3f); close()
                moveTo(3f, 5f); verticalLineTo(7f); horizontalLineTo(13f); verticalLineTo(5f); horizontalLineTo(3f); close()
                moveTo(13f, 21f); verticalLineTo(19f); horizontalLineTo(21f); verticalLineTo(17f); horizontalLineTo(13f); verticalLineTo(15f); horizontalLineTo(11f); verticalLineTo(21f); horizontalLineTo(13f); close()
                moveTo(7f, 9f); verticalLineTo(11f); horizontalLineTo(3f); verticalLineTo(13f); horizontalLineTo(7f); verticalLineTo(15f); horizontalLineTo(9f); verticalLineTo(9f); horizontalLineTo(7f); close()
                moveTo(21f, 13f); verticalLineTo(11f); horizontalLineTo(11f); verticalLineTo(13f); horizontalLineTo(21f); close()
                moveTo(15f, 9f); horizontalLineTo(17f); verticalLineTo(7f); horizontalLineTo(21f); verticalLineTo(5f); horizontalLineTo(17f); verticalLineTo(3f); horizontalLineTo(15f); verticalLineTo(9f); close()
            }
        }
    }

    val AccountTree: ImageVector by lazy {
        icon("AccountTree") {
            path(fill = fill) {
                moveTo(22f, 11f); verticalLineTo(3f); horizontalLineTo(15f); verticalLineTo(6f); horizontalLineTo(9f); verticalLineTo(3f); horizontalLineTo(2f); verticalLineTo(11f); horizontalLineTo(9f); verticalLineTo(8f); horizontalLineTo(11f); verticalLineTo(18f); horizontalLineTo(15f); verticalLineTo(21f); horizontalLineTo(22f); verticalLineTo(13f); horizontalLineTo(15f); verticalLineTo(16f); horizontalLineTo(13f); verticalLineTo(8f); horizontalLineTo(15f); verticalLineTo(11f); close()
            }
        }
    }

    val ViewList: ImageVector by lazy {
        icon("ViewList") {
            path(fill = fill) {
                moveTo(4f, 14f); horizontalLineTo(8f); verticalLineTo(10f); horizontalLineTo(4f); verticalLineTo(14f); close()
                moveTo(4f, 19f); horizontalLineTo(8f); verticalLineTo(15f); horizontalLineTo(4f); verticalLineTo(19f); close()
                moveTo(4f, 9f); horizontalLineTo(8f); verticalLineTo(5f); horizontalLineTo(4f); verticalLineTo(9f); close()
                moveTo(9f, 14f); horizontalLineTo(21f); verticalLineTo(10f); horizontalLineTo(9f); verticalLineTo(14f); close()
                moveTo(9f, 19f); horizontalLineTo(21f); verticalLineTo(15f); horizontalLineTo(9f); verticalLineTo(19f); close()
                moveTo(9f, 5f); verticalLineTo(9f); horizontalLineTo(21f); verticalLineTo(5f); horizontalLineTo(9f); close()
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight") {
            path(fill = fill) {
                moveTo(10f, 6f); lineTo(8.59f, 7.41f); lineTo(13.17f, 12f); lineTo(8.59f, 16.59f); lineTo(10f, 18f); lineTo(16f, 12f); close()
            }
        }
    }

    val PlaylistPlay: ImageVector by lazy {
        icon("PlaylistPlay") {
            path(fill = fill) {
                moveTo(3f, 10f); horizontalLineTo(14f); verticalLineTo(12f); horizontalLineTo(3f); close()
                moveTo(3f, 6f); horizontalLineTo(14f); verticalLineTo(8f); horizontalLineTo(3f); close()
                moveTo(3f, 14f); horizontalLineTo(10f); verticalLineTo(16f); horizontalLineTo(3f); close()
                moveTo(16f, 13f); verticalLineTo(21f); lineTo(22f, 17f); close()
            }
        }
    }

    val PlaylistAdd: ImageVector by lazy {
        icon("PlaylistAdd") {
            path(fill = fill) {
                moveTo(14f, 10f); horizontalLineTo(3f); verticalLineTo(12f); horizontalLineTo(14f); verticalLineTo(10f); close()
                moveTo(14f, 6f); horizontalLineTo(3f); verticalLineTo(8f); horizontalLineTo(14f); verticalLineTo(6f); close()
                moveTo(18f, 14f); verticalLineTo(10f); horizontalLineTo(16f); verticalLineTo(14f); horizontalLineTo(12f); verticalLineTo(16f); horizontalLineTo(16f); verticalLineTo(20f); horizontalLineTo(18f); verticalLineTo(16f); horizontalLineTo(22f); verticalLineTo(14f); horizontalLineTo(18f); close()
                moveTo(3f, 16f); horizontalLineTo(10f); verticalLineTo(14f); horizontalLineTo(3f); verticalLineTo(16f); close()
            }
        }
    }

    val Timer: ImageVector by lazy {
        icon("Timer") {
            path(fill = fill) {
                moveTo(9f, 1f); horizontalLineTo(15f); verticalLineTo(3f); horizontalLineTo(9f); close()
                moveTo(11f, 8f); horizontalLineTo(13f); verticalLineTo(14f); horizontalLineTo(11f); close()
                moveTo(19.03f, 7.39f); lineTo(20.45f, 5.97f)
                curveTo(20.02f, 5.46f, 19.55f, 4.98f, 19.04f, 4.56f)
                lineTo(17.62f, 5.98f)
                curveTo(16.07f, 4.74f, 14.12f, 4f, 12f, 4f)
                curveTo(7.03f, 4f, 3f, 8.03f, 3f, 13f)
                reflectiveCurveTo(7.03f, 22f, 12f, 22f)
                reflectiveCurveTo(21f, 17.97f, 21f, 13f)
                curveTo(21f, 10.88f, 20.26f, 8.93f, 19.03f, 7.39f); close()
                moveTo(12f, 20f)
                curveTo(8.13f, 20f, 5f, 16.87f, 5f, 13f)
                reflectiveCurveTo(8.13f, 6f, 12f, 6f)
                reflectiveCurveTo(19f, 9.13f, 19f, 13f)
                reflectiveCurveTo(15.87f, 20f, 12f, 20f); close()
            }
        }
    }

    val Subtitles: ImageVector by lazy {
        icon("Subtitles") {
            path(fill = fill) {
                moveTo(20f, 4f); horizontalLineTo(4f)
                curveTo(2.9f, 4f, 2f, 4.9f, 2f, 6f); verticalLineTo(18f)
                curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f); horizontalLineTo(20f)
                curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f); verticalLineTo(6f)
                curveTo(22f, 4.9f, 21.1f, 4f, 20f, 4f); close()
                moveTo(4f, 12f); horizontalLineTo(8f); verticalLineTo(14f); horizontalLineTo(4f); verticalLineTo(12f); close()
                moveTo(14f, 18f); horizontalLineTo(4f); verticalLineTo(16f); horizontalLineTo(14f); verticalLineTo(18f); close()
                moveTo(20f, 18f); horizontalLineTo(16f); verticalLineTo(16f); horizontalLineTo(20f); verticalLineTo(18f); close()
                moveTo(20f, 14f); horizontalLineTo(10f); verticalLineTo(12f); horizontalLineTo(20f); verticalLineTo(14f); close()
            }
        }
    }

    val Lyrics: ImageVector by lazy {
        icon("Lyrics") {
            path(fill = fill) {
                moveTo(4f, 5f); horizontalLineTo(16f); verticalLineTo(7f); horizontalLineTo(4f); close()
                moveTo(4f, 9f); horizontalLineTo(16f); verticalLineTo(11f); horizontalLineTo(4f); close()
                moveTo(4f, 13f); horizontalLineTo(11f); verticalLineTo(15f); horizontalLineTo(4f); close()
                moveTo(4f, 17f); horizontalLineTo(11f); verticalLineTo(19f); horizontalLineTo(4f); close()
                moveTo(18f, 10f); verticalLineTo(16.18f)
                curveTo(17.69f, 16.07f, 17.35f, 16f, 17f, 16f)
                curveTo(15.34f, 16f, 14f, 17.34f, 14f, 19f)
                reflectiveCurveTo(15.34f, 22f, 17f, 22f)
                reflectiveCurveTo(20f, 20.66f, 20f, 19f)
                verticalLineTo(12f); horizontalLineTo(22f); verticalLineTo(10f); horizontalLineTo(18f); close()
            }
        }
    }

    val Delete: ImageVector by lazy {
        icon("Delete") {
            path(fill = fill) {
                moveTo(6f, 19f); curveTo(6f, 20.1f, 6.9f, 21f, 8f, 21f); horizontalLineTo(16f)
                curveTo(17.1f, 21f, 18f, 20.1f, 18f, 19f); verticalLineTo(7f); horizontalLineTo(6f); verticalLineTo(19f); close()
                moveTo(19f, 4f); horizontalLineTo(15.5f); lineTo(14.5f, 3f); horizontalLineTo(9.5f); lineTo(8.5f, 4f); horizontalLineTo(5f); verticalLineTo(6f); horizontalLineTo(19f); verticalLineTo(4f); close()
            }
        }
    }

    val Add: ImageVector by lazy {
        icon("Add") {
            path(fill = fill) {
                moveTo(19f, 13f); horizontalLineTo(13f); verticalLineTo(19f); horizontalLineTo(11f); verticalLineTo(13f)
                horizontalLineTo(5f); verticalLineTo(11f); horizontalLineTo(11f); verticalLineTo(5f); horizontalLineTo(13f)
                verticalLineTo(11f); horizontalLineTo(19f); verticalLineTo(13f); close()
            }
        }
    }

    val Cloud: ImageVector by lazy {
        icon("Cloud") {
            path(fill = fill) {
                moveTo(19.35f, 10.04f)
                curveTo(18.67f, 6.59f, 15.64f, 4f, 12f, 4f)
                curveTo(9.11f, 4f, 6.6f, 5.64f, 5.35f, 8.04f)
                curveTo(2.34f, 8.36f, 0f, 10.91f, 0f, 14f)
                curveTo(0f, 17.31f, 2.69f, 20f, 6f, 20f)
                horizontalLineTo(19f)
                curveTo(21.76f, 20f, 24f, 17.76f, 24f, 15f)
                curveTo(24f, 12.36f, 21.95f, 10.22f, 19.35f, 10.04f)
                close()
            }
        }
    }

    val Smartphone: ImageVector by lazy {
        icon("Smartphone") {
            path(fill = fill) {
                moveTo(17f, 1.01f); lineTo(7f, 1f)
                curveTo(5.9f, 1f, 5f, 1.9f, 5f, 3f); verticalLineTo(21f)
                curveTo(5f, 22.1f, 5.9f, 23f, 7f, 23f); horizontalLineTo(17f)
                curveTo(18.1f, 23f, 19f, 22.1f, 19f, 21f); verticalLineTo(3f)
                curveTo(19f, 1.9f, 18.1f, 1.01f, 17f, 1.01f); close()
                moveTo(17f, 19f); horizontalLineTo(7f); verticalLineTo(5f); horizontalLineTo(17f); verticalLineTo(19f); close()
            }
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings") {
            path(fill = fill) {
                moveTo(19.14f, 12.94f)
                curveTo(19.18f, 12.64f, 19.2f, 12.33f, 19.2f, 12f)
                reflectiveCurveTo(19.18f, 11.36f, 19.14f, 11.06f)
                lineTo(21.16f, 9.48f)
                curveTo(21.34f, 9.34f, 21.39f, 9.07f, 21.28f, 8.87f)
                lineTo(19.36f, 5.55f)
                curveTo(19.24f, 5.33f, 18.99f, 5.26f, 18.77f, 5.33f)
                lineTo(16.38f, 6.29f)
                curveTo(15.88f, 5.91f, 15.35f, 5.59f, 14.76f, 5.35f)
                lineTo(14.4f, 2.81f)
                curveTo(14.36f, 2.57f, 14.16f, 2.4f, 13.92f, 2.4f)
                horizontalLineTo(10.08f)
                curveTo(9.84f, 2.4f, 9.65f, 2.57f, 9.61f, 2.81f)
                lineTo(9.25f, 5.35f)
                curveTo(8.66f, 5.59f, 8.12f, 5.92f, 7.63f, 6.29f)
                lineTo(5.24f, 5.33f)
                curveTo(5.02f, 5.25f, 4.77f, 5.33f, 4.65f, 5.55f)
                lineTo(2.74f, 8.87f)
                curveTo(2.62f, 9.08f, 2.66f, 9.34f, 2.86f, 9.48f)
                lineTo(4.88f, 11.06f)
                curveTo(4.84f, 11.36f, 4.8f, 11.69f, 4.8f, 12f)
                reflectiveCurveTo(4.82f, 12.64f, 4.86f, 12.94f)
                lineTo(2.84f, 14.52f)
                curveTo(2.66f, 14.66f, 2.61f, 14.93f, 2.72f, 15.13f)
                lineTo(4.64f, 18.45f)
                curveTo(4.76f, 18.67f, 5.01f, 18.74f, 5.23f, 18.67f)
                lineTo(7.62f, 17.71f)
                curveTo(8.12f, 18.09f, 8.65f, 18.41f, 9.24f, 18.65f)
                lineTo(9.6f, 21.19f)
                curveTo(9.65f, 21.43f, 9.84f, 21.6f, 10.08f, 21.6f)
                horizontalLineTo(13.92f)
                curveTo(14.16f, 21.6f, 14.36f, 21.43f, 14.39f, 21.19f)
                lineTo(14.75f, 18.65f)
                curveTo(15.34f, 18.41f, 15.88f, 18.09f, 16.37f, 17.71f)
                lineTo(18.76f, 18.67f)
                curveTo(18.98f, 18.75f, 19.23f, 18.67f, 19.35f, 18.45f)
                lineTo(21.27f, 15.13f)
                curveTo(21.39f, 14.91f, 21.34f, 14.66f, 21.15f, 14.52f)
                lineTo(19.14f, 12.94f); close()
                moveTo(12f, 15.6f)
                curveTo(10.02f, 15.6f, 8.4f, 13.98f, 8.4f, 12f)
                reflectiveCurveTo(10.02f, 8.4f, 12f, 8.4f)
                reflectiveCurveTo(15.6f, 10.02f, 15.6f, 12f)
                reflectiveCurveTo(13.98f, 15.6f, 12f, 15.6f); close()
            }
        }
    }

    val History: ImageVector by lazy {
        icon("History") {
            path(fill = fill) {
                moveTo(13f, 3f)
                curveTo(8.03f, 3f, 4f, 7.03f, 4f, 12f)
                horizontalLineTo(1f); lineTo(4.89f, 15.89f); lineTo(4.96f, 16.03f); lineTo(9f, 12f); horizontalLineTo(6f)
                curveTo(6f, 8.13f, 9.13f, 5f, 13f, 5f)
                reflectiveCurveTo(20f, 8.13f, 20f, 12f)
                reflectiveCurveTo(16.87f, 19f, 13f, 19f)
                curveTo(11.07f, 19f, 9.32f, 18.21f, 8.06f, 16.94f)
                lineTo(6.64f, 18.36f)
                curveTo(8.27f, 19.99f, 10.51f, 21f, 13f, 21f)
                curveTo(17.97f, 21f, 22f, 16.97f, 22f, 12f)
                reflectiveCurveTo(17.97f, 3f, 13f, 3f); close()
                moveTo(12f, 8f); verticalLineTo(13f); lineTo(16.28f, 15.54f); lineTo(17f, 14.33f)
                lineTo(13.5f, 12.25f); verticalLineTo(8f); horizontalLineTo(12f); close()
            }
        }
    }

    val Shield: ImageVector by lazy {
        icon("Shield") {
            path(fill = fill) {
                moveTo(12f, 1f); lineTo(3f, 5f); verticalLineTo(11f)
                curveTo(3f, 16.55f, 6.84f, 21.74f, 12f, 23f)
                curveTo(17.16f, 21.74f, 21f, 16.55f, 21f, 11f); verticalLineTo(5f); lineTo(12f, 1f); close()
                moveTo(12f, 11.99f); horizontalLineTo(19f)
                curveTo(18.47f, 16.11f, 15.72f, 19.78f, 12f, 20.93f)
                verticalLineTo(12f); horizontalLineTo(5f); verticalLineTo(6.3f); lineTo(12f, 3.19f); verticalLineTo(11.99f); close()
            }
        }
    }

    val Notifications: ImageVector by lazy {
        icon("Notifications") {
            path(fill = fill) {
                moveTo(12f, 22f)
                curveTo(13.1f, 22f, 14f, 21.1f, 14f, 20f); horizontalLineTo(10f)
                curveTo(10f, 21.1f, 10.89f, 22f, 12f, 22f); close()
                moveTo(18f, 16f); verticalLineTo(11f)
                curveTo(18f, 7.93f, 16.36f, 5.36f, 13.5f, 4.68f); verticalLineTo(4f)
                curveTo(13.5f, 3.17f, 12.83f, 2.5f, 12f, 2.5f)
                reflectiveCurveTo(10.5f, 3.17f, 10.5f, 4f); verticalLineTo(4.68f)
                curveTo(7.63f, 5.36f, 6f, 7.92f, 6f, 11f); verticalLineTo(16f)
                lineTo(4f, 18f); verticalLineTo(19f); horizontalLineTo(20f); verticalLineTo(18f); lineTo(18f, 16f); close()
            }
        }
    }
}
