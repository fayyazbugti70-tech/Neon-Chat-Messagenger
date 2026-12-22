package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom crisp vector icons for Neon Chat with balanced, symmetrical geometry.
 */
object NeonIcons {

    /**
     * Outlined 3-segment Status/Story ring with a centered plus sign.
     */
    val Story: ImageVector by lazy {
        buildStoryIcon(ringStroke = 2.0f, plusStroke = 2.0f, name = "NeonIcons.Story")
    }

    /**
     * Bold 3-segment Status/Story ring with a centered plus sign (active tab).
     */
    val StoryFilled: ImageVector by lazy {
        buildStoryIcon(ringStroke = 2.6f, plusStroke = 2.35f, name = "NeonIcons.StoryFilled")
    }

    /**
     * Sharp symmetrical shield outline containing a straight, centered 45° checkmark.
     */
    val AdminShield: ImageVector by lazy {
        ImageVector.Builder(
            name = "NeonIcons.AdminShield",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 2.4f)
                lineTo(19.4f, 5.4f)
                lineTo(19.4f, 11.2f)
                curveTo(19.4f, 16.0f, 16.2f, 19.8f, 12f, 21.6f)
                curveTo(7.8f, 19.8f, 4.6f, 16.0f, 4.6f, 11.2f)
                lineTo(4.6f, 5.4f)
                close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Exact 45° symmetrical checkmark centered on x = 12f
                moveTo(8.3f, 11.9f)
                lineTo(10.8f, 14.4f)
                lineTo(15.7f, 9.5f)
            }
        }.build()
    }

    /**
     * Bold filled symmetrical shield with a crisp EvenOdd cutout of a straight,
     * centered 45° checkmark — clearly legible at small nav-bar sizes.
     */
    val AdminShieldFilled: ImageVector by lazy {
        ImageVector.Builder(
            name = "NeonIcons.AdminShieldFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            ) {
                // Outer symmetrical shield contour
                moveTo(12f, 2.0f)
                lineTo(20.0f, 5.2f)
                lineTo(20.0f, 11.2f)
                curveTo(20.0f, 16.4f, 16.5f, 20.4f, 12f, 22.1f)
                curveTo(7.5f, 20.4f, 4.0f, 16.4f, 4.0f, 11.2f)
                lineTo(4.0f, 5.2f)
                close()

                // Exact 90° mitered 45° checkmark cutout (center x = 12.0f)
                moveTo(8.84f, 11.16f)
                lineTo(10.70f, 13.02f)
                lineTo(15.16f, 8.56f)
                lineTo(16.64f, 10.04f)
                lineTo(10.70f, 15.98f)
                lineTo(7.36f, 12.64f)
                close()
            }
        }.build()
    }

    private fun buildStoryIcon(
        ringStroke: Float,
        plusStroke: Float,
        name: String,
    ): ImageVector {
        // 3 symmetrical 88° rounded arcs separated by 32° gaps around (12, 12), r = 9
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = ringStroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Top-right arc: -74° to +14°
                moveTo(14.48f, 3.35f)
                arcTo(
                    horizontalEllipseRadius = 9f,
                    verticalEllipseRadius = 9f,
                    theta = 0f,
                    isMoreThanHalf = false,
                    isPositiveArc = true,
                    x1 = 20.73f,
                    y1 = 14.18f,
                )
                // Bottom arc: +46° to +134°
                moveTo(18.25f, 18.47f)
                arcTo(
                    horizontalEllipseRadius = 9f,
                    verticalEllipseRadius = 9f,
                    theta = 0f,
                    isMoreThanHalf = false,
                    isPositiveArc = true,
                    x1 = 5.75f,
                    y1 = 18.47f,
                )
                // Top-left arc: +166° to +254°
                moveTo(3.27f, 14.18f)
                arcTo(
                    horizontalEllipseRadius = 9f,
                    verticalEllipseRadius = 9f,
                    theta = 0f,
                    isMoreThanHalf = false,
                    isPositiveArc = true,
                    x1 = 9.52f,
                    y1 = 3.35f,
                )
            }
            // Centered plus sign
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = plusStroke,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 8.6f)
                lineTo(12f, 15.4f)
                moveTo(8.6f, 12f)
                lineTo(15.4f, 12f)
            }
        }.build()
    }
}
