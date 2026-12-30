package com.example.ui.ai

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val NavinAiStarForestGreen = Color(0xFF1B4332)
val NavinAiStarRoyalGold = Color(0xFF9C8436)
val NavinAiMintPillBg = Color(0xFFDCECE3)

/**
 * Shared official Navin AI emblem:
 * A clean light mint-green rounded pill background (#DCECE3) containing three
 * dark forest-green (#1B4332) 4-point sparkle stars. No circle or gold border.
 */
@Composable
fun NavinAiLogo(
    size: Dp = 32.dp,
    primaryColor: Color = NavinAiStarForestGreen,
    @Suppress("UNUSED_PARAMETER") accentColor: Color = NavinAiStarRoyalGold,
    @Suppress("UNUSED_PARAMETER") glowAlpha: Float = 0f,
    contentDescription: String? = "Navin AI",
    modifier: Modifier = Modifier,
    badgeColor: Color = NavinAiMintPillBg,
    @Suppress("UNUSED_PARAMETER") borderColor: Color = Color.Transparent
) {
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        modifier
    }

    val pillWidth = size * 1.48f
    val pillHeight = size

    Canvas(modifier = semanticsModifier.size(width = pillWidth, height = pillHeight)) {
        val w = this.size.width
        val h = this.size.height

        // Light mint-green rounded pill background (no circle, no border)
        drawRoundRect(
            color = badgeColor,
            size = Size(w, h),
            cornerRadius = CornerRadius(h / 2f, h / 2f)
        )

        // Always keep crisp dark forest-green stars inside the mint-green pill
        val starColor = primaryColor.takeIf { it != Color.White } ?: NavinAiStarForestGreen

        // 1. Primary large 4-point sparkle star (left-center)
        drawPath(
            path = createFourPointStarPath(
                cx = w * 0.42f,
                cy = h * 0.54f,
                outerRadiusX = h * 0.28f,
                outerRadiusY = h * 0.30f,
                innerFactor = 0.26f
            ),
            color = starColor
        )

        // 2. Medium top-right 4-point sparkle star
        drawPath(
            path = createFourPointStarPath(
                cx = w * 0.67f,
                cy = h * 0.33f,
                outerRadiusX = h * 0.14f,
                outerRadiusY = h * 0.15f,
                innerFactor = 0.27f
            ),
            color = starColor
        )

        // 3. Small bottom-right 4-point sparkle star
        drawPath(
            path = createFourPointStarPath(
                cx = w * 0.66f,
                cy = h * 0.69f,
                outerRadiusX = h * 0.095f,
                outerRadiusY = h * 0.105f,
                innerFactor = 0.28f
            ),
            color = starColor
        )
    }
}

/**
 * Convenience preset for dark backgrounds using the exact same uniform mint-green pill logo.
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
        moveTo(cx, cy - outerRadiusY)
        quadraticTo(cx + ix * 0.35f, cy - iy * 0.35f, cx + outerRadiusX, cy)
        quadraticTo(cx + ix * 0.35f, cy + iy * 0.35f, cx, cy + outerRadiusY)
        quadraticTo(cx - ix * 0.35f, cy + iy * 0.35f, cx - outerRadiusX, cy)
        quadraticTo(cx - ix * 0.35f, cy - iy * 0.35f, cx, cy - outerRadiusY)
        close()
    }
}
