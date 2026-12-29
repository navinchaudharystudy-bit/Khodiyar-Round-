package com.example.ui.ai

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg

/**
 * Shared non-circular Navin AI emblem: an open gleaming three-star Sparkles mark
 * (one primary four-point star + two smaller accent stars) with zero circular ring,
 * zero background circle, and zero border.
 */
@Composable
fun NavinAiLogo(
    size: Dp = 32.dp,
    primaryColor: Color = HeaderDeepGreen,
    accentColor: Color = HeaderRoyalGold,
    glowAlpha: Float = 0f,
    contentDescription: String? = "Navin AI",
    modifier: Modifier = Modifier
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

        // Optional soft ambient radial glow behind the welcome mark (not a circle border or ring)
        if (glowAlpha > 0f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = glowAlpha),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.48f, h * 0.50f),
                    radius = w * 0.52f
                ),
                radius = w * 0.52f,
                center = Offset(w * 0.48f, h * 0.50f)
            )
        }

        val mainBrush = Brush.linearGradient(
            colors = listOf(primaryColor, accentColor),
            start = Offset(w * 0.14f, h * 0.18f),
            end = Offset(w * 0.78f, h * 0.88f)
        )

        // 1. Primary large 4-pointed star (slightly left & centered, matching Sparkles silhouette)
        drawPath(
            path = createFourPointStarPath(
                cx = w * 0.44f,
                cy = h * 0.54f,
                outerRadiusX = w * 0.36f,
                outerRadiusY = h * 0.40f,
                innerFactor = 0.24f
            ),
            brush = mainBrush
        )

        // 2. Medium top-right accent 4-pointed star
        drawPath(
            path = createFourPointStarPath(
                cx = w * 0.79f,
                cy = h * 0.26f,
                outerRadiusX = w * 0.16f,
                outerRadiusY = h * 0.18f,
                innerFactor = 0.25f
            ),
            color = accentColor
        )

        // 3. Small bottom-right / lower sparkle star
        drawPath(
            path = createFourPointStarPath(
                cx = w * 0.78f,
                cy = h * 0.74f,
                outerRadiusX = w * 0.105f,
                outerRadiusY = h * 0.115f,
                innerFactor = 0.26f
            ),
            color = primaryColor.copy(alpha = 0.88f)
        )
    }
}

/**
 * Convenience preset for dark forest-green headers and buttons.
 */
@Composable
fun NavinAiLogoOnDark(
    size: Dp = 28.dp,
    contentDescription: String? = "Navin AI",
    modifier: Modifier = Modifier
) {
    NavinAiLogo(
        size = size,
        primaryColor = HeroPillGoldBg,
        accentColor = Color.White,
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
