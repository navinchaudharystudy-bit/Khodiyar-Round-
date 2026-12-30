package com.example.ui.ai

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val NavinAiStarForestGreen = Color(0xFF1B4332)
val NavinAiStarRoyalGold = Color(0xFFB0892B)
val NavinAiStarIvoryBg = Color(0xFFFAF9F4)

/**
 * Shared official Navin AI emblem:
 * Forest Green (#1B4332) three-star Sparkles mark centered inside a soft white/ivory
 * circular background (#FAF9F4) with a thin Royal Gold (#B0892B) border.
 */
@Composable
fun NavinAiLogo(
    size: Dp = 32.dp,
    primaryColor: Color = NavinAiStarForestGreen,
    @Suppress("UNUSED_PARAMETER") accentColor: Color = NavinAiStarRoyalGold,
    glowAlpha: Float = 0f,
    contentDescription: String? = "Navin AI",
    modifier: Modifier = Modifier,
    badgeColor: Color = NavinAiStarIvoryBg,
    borderColor: Color = NavinAiStarRoyalGold
) {
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        modifier
    }

    Canvas(modifier = semanticsModifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val minDim = minOf(w, h)
        val center = Offset(w / 2f, h / 2f)
        val strokePx = (minDim * 0.048f).coerceIn(1.dp.toPx(), 2.dp.toPx())
        val radius = (minDim - strokePx) / 2f

        // Optional subtle radial glow behind the circular badge (for welcome hero)
        if (glowAlpha > 0f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        borderColor.copy(alpha = glowAlpha),
                        Color.Transparent
                    ),
                    center = center,
                    radius = minDim * 0.56f
                ),
                radius = minDim * 0.56f,
                center = center
            )
        }

        // Soft white/ivory circular background
        drawCircle(
            color = badgeColor,
            radius = radius,
            center = center
        )

        // Thin Royal Gold border (#B0892B)
        drawCircle(
            color = borderColor,
            radius = radius,
            center = center,
            style = Stroke(width = strokePx)
        )

        // Forest Green (#1B4332) star color (always keeps crisp contrast inside ivory circle)
        val starColor = primaryColor.takeIf { it != Color.White } ?: NavinAiStarForestGreen

        // Scale stars comfortably inside the circular badge
        val innerScale = 0.68f
        val left = (w - minDim * innerScale) / 2f
        val top = (h - minDim * innerScale) / 2f
        val sw = minDim * innerScale
        val sh = minDim * innerScale

        // 1. Primary large 4-pointed star
        drawPath(
            path = createFourPointStarPath(
                cx = left + sw * 0.44f,
                cy = top + sh * 0.54f,
                outerRadiusX = sw * 0.36f,
                outerRadiusY = sh * 0.40f,
                innerFactor = 0.24f
            ),
            color = starColor
        )

        // 2. Medium top-right accent 4-pointed star
        drawPath(
            path = createFourPointStarPath(
                cx = left + sw * 0.79f,
                cy = top + sh * 0.26f,
                outerRadiusX = sw * 0.16f,
                outerRadiusY = sh * 0.18f,
                innerFactor = 0.25f
            ),
            color = starColor.copy(alpha = 0.90f)
        )

        // 3. Small bottom-right sparkle star
        drawPath(
            path = createFourPointStarPath(
                cx = left + sw * 0.78f,
                cy = top + sh * 0.74f,
                outerRadiusX = sw * 0.105f,
                outerRadiusY = sh * 0.115f,
                innerFactor = 0.26f
            ),
            color = starColor.copy(alpha = 0.78f)
        )
    }
}

/**
 * Convenience preset for dark forest-green headers and buttons:
 * uses the same crisp Forest Green (#1B4332) star inside a soft ivory circle with thin Royal Gold border.
 */
@Composable
fun NavinAiLogoOnDark(
    size: Dp = 28.dp,
    contentDescription: String? = "Navin AI",
    modifier: Modifier = Modifier
) {
    NavinAiLogo(
        size = size,
        primaryColor = NavinAiStarForestGreen,
        accentColor = NavinAiStarRoyalGold,
        contentDescription = contentDescription,
        modifier = modifier
    )
}

private fun createFourPointStarPath(
    cx: Float,
    cy: Float,
    outerRadiusX: Float,
    outerRadiusY: Float,
    innerFactor: Float
): Path {
    val ix = outerRadiusX * innerFactor
    val iy = outerRadiusY * innerFactor
    return Path().apply {
        moveTo(cx, cy - outerRadiusY) // Top tip
        quadraticTo(cx + ix * 0.35f, cy - iy * 0.35f, cx + outerRadiusX, cy) // Right tip
        quadraticTo(cx + ix * 0.35f, cy + iy * 0.35f, cx, cy + outerRadiusY) // Bottom tip
        quadraticTo(cx - ix * 0.35f, cy + iy * 0.35f, cx - outerRadiusX, cy) // Left tip
        quadraticTo(cx - ix * 0.35f, cy - iy * 0.35f, cx, cy - outerRadiusY) // Back to top
        close()
    }
}
